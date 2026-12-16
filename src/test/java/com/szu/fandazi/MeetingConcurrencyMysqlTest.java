package com.szu.fandazi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.JwtUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 真实 MySQL 8 上的并发回归测试。
 * <p>
 * 为什么必须用 MySQL：DEF-03（最后一席超员）和 DEF-04（首次并发置顶 500）的根因都是
 * InnoDB 默认的 REPEATABLE-READ —— 拿到饭局行锁后，普通 SELECT 读到的仍是本事务的旧快照；
 * H2 复现不了这个语义，所以这组用例只在 -Dmeeting.test.profile=mysql-it 下执行。
 * <p>
 * 每个用例自己造数据、结束后按外键顺序清理，不依赖测试执行顺序。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles(resolver = MeetingTestProfiles.class)
@EnabledIfSystemProperty(named = "meeting.test.profile", matches = "mysql-it")
class MeetingConcurrencyMysqlTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JwtUtil jwtUtil;

	@Autowired
	private JdbcTemplate jdbc;

	private final List<Long> createdParties = new CopyOnWriteArrayList<>();

	private record Resp(int status, JsonNode json) {
	}

	private Resp call(MockHttpServletRequestBuilder builder, long userId, Object body) throws Exception {
		builder.header("Authorization", "Bearer " + jwtUtil.createToken(userId));
		if (body != null) {
			builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
		}
		MockHttpServletResponse response = mvc.perform(builder).andReturn().getResponse();
		String text = response.getContentAsString(StandardCharsets.UTF_8);
		JsonNode json = text == null || text.isBlank() ? null : objectMapper.readTree(text);
		return new Resp(response.getStatus(), json);
	}

	private Map<String, Object> partyBody(String title, String mealTime, int capacity) {
		Map<String, Object> point = new LinkedHashMap<>();
		point.put("floorLabel", "三楼");
		point.put("anchorKind", "STALL");
		point.put("anchorId", "201");
		point.put("directionCode", "LEFT");
		point.put("distanceCode", "M5");
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("title", title);
		body.put("mealTime", mealTime);
		body.put("canteenId", "101");
		body.put("stallId", "201");
		body.put("capacity", capacity);
		body.put("remark", "并发测试");
		body.put("signFoodCode", "leg");
		body.put("point", point);
		return body;
	}

	private String createParty(long ownerId, String title, int capacity) throws Exception {
		Resp r = call(post("/api/parties"), ownerId, partyBody(title, Dates.format(Dates.now().plusHours(2)), capacity));
		assertEquals(201, r.status(), String.valueOf(r.json()));
		String partyId = r.json().path("data").path("partyId").asText();
		createdParties.add(Long.parseLong(partyId));
		return partyId;
	}

	/** 按外键顺序清理本用例创建的饭局；清理后集合牌编号自动释放。 */
	@AfterEach
	void cleanupCreatedParties() {
		for (Long id : createdParties) {
			jdbc.update("DELETE FROM party_seat_pin WHERE party_id = ?", id);
			jdbc.update("DELETE FROM party_message WHERE party_id = ?", id);
			jdbc.update("DELETE FROM system_notification WHERE party_id = ?", id);
			jdbc.update("DELETE FROM party_location WHERE party_id = ?", id);
			jdbc.update("DELETE FROM user_party_record WHERE party_id = ?", id);
			jdbc.update("DELETE FROM party_window WHERE party_id = ?", id);
			jdbc.update("DELETE FROM party WHERE id = ?", id);
		}
		createdParties.clear();
	}

	/**
	 * DEF-03：容量 2 的饭局只剩 1 席，两名用户并发加入。
	 * 期望一个 201、一个 409 PARTY_FULL，库中有效成员为 2，不允许超员。
	 */
	@Test
	void concurrentJoinLastSeatNeverOversells() throws Exception {
		for (int round = 1; round <= 3; round++) {
			// 每轮使用独立时段，保留原有最后一席竞争断言。
            Resp setup = call(post("/api/parties"), 1, partyBody("并发最后一席" + round, Dates.format(Dates.now().plusHours(round * 2L)), 2));
            assertEquals(201, setup.status());
            String partyId = setup.json().path("data").path("partyId").asText();
			long pid = Long.parseLong(partyId);
			ExecutorService pool = Executors.newFixedThreadPool(2);
			CountDownLatch ready = new CountDownLatch(2);
			CountDownLatch start = new CountDownLatch(1);
			try {
				Future<Resp> f2 = pool.submit(() -> {
					ready.countDown();
					start.await();
					return call(post("/api/parties/" + partyId + "/members"), 2, Map.of());
				});
				Future<Resp> f3 = pool.submit(() -> {
					ready.countDown();
					start.await();
					return call(post("/api/parties/" + partyId + "/members"), 3, Map.of());
				});
				assertTrue(ready.await(10, TimeUnit.SECONDS), "并发线程未就绪");
				start.countDown();
				Resp a = f2.get(30, TimeUnit.SECONDS);
				Resp b = f3.get(30, TimeUnit.SECONDS);
				int ok = (a.status() == 201 ? 1 : 0) + (b.status() == 201 ? 1 : 0);
				int full = ((a.status() == 409 && "PARTY_FULL".equals(a.json().path("code").asText())) ? 1 : 0)
						+ ((b.status() == 409 && "PARTY_FULL".equals(b.json().path("code").asText())) ? 1 : 0);
				assertEquals(1, ok, "只能有一个用户加入成功: " + a + ", " + b);
				assertEquals(1, full, "另一个请求应为 409 PARTY_FULL: " + a + ", " + b);
				Integer active = jdbc.queryForObject(
						"SELECT COUNT(*) FROM user_party_record WHERE party_id = ? AND left_at IS NULL", Integer.class, pid);
				assertEquals(2, active, "并发最后一席后有效成员必须等于容量");
				Resp detail = call(get("/api/parties/" + partyId), 1, null);
				assertEquals(2, detail.json().path("data").path("memberCount").asInt());
				assertEquals("FULL", detail.json().path("data").path("status").asText());
			} finally {
				pool.shutdownNow();
			}
			// 清理本轮数据，下一轮重新建局（避免上一轮满员/成员状态影响本轮）
			cleanupRound(pid);
		}
	}

	private void cleanupRound(Long id) {
		jdbc.update("DELETE FROM party_seat_pin WHERE party_id = ?", id);
		jdbc.update("DELETE FROM party_message WHERE party_id = ?", id);
		jdbc.update("DELETE FROM system_notification WHERE party_id = ?", id);
		jdbc.update("DELETE FROM party_location WHERE party_id = ?", id);
		jdbc.update("DELETE FROM user_party_record WHERE party_id = ?", id);
		jdbc.update("DELETE FROM party_window WHERE party_id = ?", id);
		jdbc.update("DELETE FROM party WHERE id = ?", id);
		createdParties.remove(id);
	}

	/**
	 * DEF-04：饭局还没有置顶记录时，发起人并发置顶两条不同位置消息。
	 * 期望全部 200，库中只保留一条置顶记录，不再出现主键冲突 500。
	 */
	@Test
	void concurrentFirstSeatPinNeverFails() throws Exception {
		String partyId = createParty(1, "并发首次置顶", 4);
		Resp loc1 = call(post("/api/parties/" + partyId + "/messages"), 1, locationBody("ploc1", "201"));
		Resp loc2 = call(post("/api/parties/" + partyId + "/messages"), 1, locationBody("ploc2", "202"));
		assertEquals(201, loc1.status(), String.valueOf(loc1.json()));
		assertEquals(201, loc2.status(), String.valueOf(loc2.json()));
		String seq1 = loc1.json().path("data").path("seq").asText();
		String seq2 = loc2.json().path("data").path("seq").asText();

		int threads = 10;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Resp>> futures = new ArrayList<>();
		try {
			for (int i = 0; i < threads; i++) {
				final String seq = (i % 2 == 0) ? seq1 : seq2;
				futures.add(pool.submit(() -> {
					ready.countDown();
					start.await();
					return call(put("/api/parties/" + partyId + "/seat-pin"), 1, Map.of("messageSeq", seq));
				}));
			}
			assertTrue(ready.await(10, TimeUnit.SECONDS), "并发线程未就绪");
			start.countDown();
			for (Future<Resp> future : futures) {
				Resp r = future.get(30, TimeUnit.SECONDS);
				assertEquals(200, r.status(), "并发置顶不应 500: " + r.json());
			}
			Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM party_seat_pin WHERE party_id = ?",
					Integer.class, Long.parseLong(partyId));
			assertEquals(1, rows, "每局只能保留一条置顶记录");
			Resp detail = call(get("/api/parties/" + partyId), 1, null);
			assertFalse(detail.json().path("data").path("pin").isNull());
		} finally {
			pool.shutdownNow();
		}
	}

	private Map<String, Object> locationBody(String clientMsgId, String stallId) {
		Map<String, Object> location = new LinkedHashMap<>();
		location.put("floorLabel", "三楼");
		location.put("anchorKind", "STALL");
		location.put("anchorId", stallId);
		location.put("directionCode", "LEFT");
		location.put("distanceCode", "M5");
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("clientMsgId", clientMsgId);
		body.put("messageKind", "LOCATION");
		body.put("location", location);
		return body;
	}

	/**
	 * 同一根因的主动加固：未满员时多名用户并发给同一局添加同一个候选窗口。
	 * 期望全部 201（重复添加幂等），窗口表只有 1 行，不再因快照读到 0 而重复 INSERT 撞主键。
	 */
	@Test
	void concurrentAddSameWindowNeverFails() throws Exception {
		String partyId = createParty(1, "并发添加窗口", 4);
		long[] users = { 1L, 2L, 3L, 7L };
		int threads = 6;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Resp>> futures = new ArrayList<>();
		try {
			for (int i = 0; i < threads; i++) {
				final long userId = users[i % users.length];
				futures.add(pool.submit(() -> {
					ready.countDown();
					start.await();
					return call(post("/api/parties/" + partyId + "/windows"), userId, Map.of("stallId", "202"));
				}));
			}
			assertTrue(ready.await(10, TimeUnit.SECONDS), "并发线程未就绪");
			start.countDown();
			for (Future<Resp> future : futures) {
				Resp r = future.get(30, TimeUnit.SECONDS);
				assertEquals(201, r.status(), "并发重复添加窗口应幂等成功: " + r.json());
			}
			Integer rows = jdbc.queryForObject(
					"SELECT COUNT(*) FROM party_window WHERE party_id = ? AND stall_id = 202", Integer.class,
					Long.parseLong(partyId));
			assertEquals(1, rows);
		} finally {
			pool.shutdownNow();
		}
	}

	/**
	 * 同一根因的主动加固：同一食堂并发发起多个饭局，必须分到不同集合牌编号。
	 * 期望 4 个请求全部 201、编号互不相同，不再因旧快照算重号撞唯一键。
	 */
	@Test
	void concurrentPartyCreationAllocatesDistinctSigns() throws Exception {
		long[] users = { 1L, 2L, 3L, 7L };
		String mealTime = Dates.format(Dates.now().plusHours(2));
		ExecutorService pool = Executors.newFixedThreadPool(users.length);
		CountDownLatch ready = new CountDownLatch(users.length);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Resp>> futures = new ArrayList<>();
		try {
			for (int i = 0; i < users.length; i++) {
				final long userId = users[i];
				final String title = "并发发牌" + i;
				futures.add(pool.submit(() -> {
					ready.countDown();
					start.await();
					return call(post("/api/parties"), userId, partyBody(title, mealTime, 2));
				}));
			}
			assertTrue(ready.await(10, TimeUnit.SECONDS), "并发线程未就绪");
			start.countDown();
			Set<String> signs = new HashSet<>();
			for (Future<Resp> future : futures) {
				Resp r = future.get(30, TimeUnit.SECONDS);
				assertEquals(201, r.status(), "并发发起饭局不应 500: " + r.json());
				String signNo = r.json().path("data").path("sign").path("no").asText();
				assertTrue(signs.add(signNo), "同一食堂的有效集合牌编号不能重复: " + signNo);
				createdParties.add(Long.parseLong(r.json().path("data").path("partyId").asText()));
			}
			assertEquals(users.length, signs.size());
		} finally {
			pool.shutdownNow();
		}
	}

    @Test
    void concurrentJoinDifferentPartiesSamePerson() throws Exception {
        String a=createParty(1,"并发甲",4), b=createParty(2,"并发乙",4);
        ExecutorService pool=Executors.newFixedThreadPool(2);
        CountDownLatch start=new CountDownLatch(1);
        try {
            List<Future<Resp>> requests=new ArrayList<>();
            for (String id:List.of(a,b)) requests.add(pool.submit(()->{
                start.await();
                return call(post("/api/parties/"+id+"/members"),3,Map.of("stallId","201"));
            }));
            start.countDown();
            Set<Integer> codes=new HashSet<>();
            for(var request:requests) {
                Resp response=request.get(15,TimeUnit.SECONDS);
                codes.add(response.status());
                if(response.status()==409) assertEquals("PARTY_TIME_CONFLICT",response.json().path("code").asText());
            }
            assertEquals(Set.of(201,409),codes);
        } finally {pool.shutdownNow();}
    }
}
