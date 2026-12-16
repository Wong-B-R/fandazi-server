package com.szu.fandazi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.service.PartySchedulerService;
import com.szu.fandazi.service.NotificationService;
import com.szu.fandazi.service.ReminderService;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.JwtUtil;
import org.springframework.mock.web.MockHttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 集合助手版接口验收（H2 内存库 + MockMvc）。
 * 覆盖：手机号登录、校园认证审核、食堂字典、饭局创建/集合牌/位置、参与与退出、
 * 快捷群聊去重/游标/未读、出发到达、座位置顶、站内提醒、会话列表。
 */
@SpringBootTest(properties = "food.admin.password=mock-login-for-test")
@AutoConfigureMockMvc
@ActiveProfiles(resolver = MeetingTestProfiles.class)
@Transactional
class MeetingAssistantApiTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JwtUtil jwtUtil;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ReminderService reminderService;

	@Autowired
	private PartySchedulerService schedulerService;

	@Autowired
	private NotificationService notificationService;

	@Test
	void adminWebLoginAndDashboard() throws Exception {
		String login = "/api/food/admin/login";
		assertEquals(401, call(post(login), 0, Map.of("username","admin","password","wrong")).status());
		Resp result = call(post(login), 0, Map.of("username","admin","password","mock-login-for-test"));
		assertEquals(200, result.status());
		String token = result.json().path("data").path("token").asText();
		assertEquals(200, call(get("/api/food/admin").header("Authorization","Bearer "+token),0,null).status());
		assertEquals(403, call(get("/api/food/admin"),1,null).status());
	}

	private record Resp(int status, JsonNode json) {
	}

	private Resp call(MockHttpServletRequestBuilder builder, long userId, Object body) throws Exception {
		if (userId > 0) {
			builder.header("Authorization", "Bearer " + jwtUtil.createToken(userId));
		}
		if (body != null) {
			builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
		}
		MockHttpServletResponse response = mvc.perform(builder).andReturn().getResponse();
		String text = response.getContentAsString(StandardCharsets.UTF_8);
		JsonNode json = text == null || text.isBlank() ? null : objectMapper.readTree(text);
		return new Resp(response.getStatus(), json);
	}

	private String future(int minutes) {
		return Dates.format(Dates.now().plusMinutes(minutes));
	}

	/** 发起饭局的最小合法请求体（荔山食堂 101 / 三楼香酥鸡腿窗口 201 / 约定点在窗口左侧 5 米）。 */
	private Map<String, Object> partyBody(String title, String mealTime, int capacity) {
		Map<String, Object> point = new LinkedHashMap<>();
		point.put("floorLabel", "三楼");
		point.put("anchorKind", "STALL");
		point.put("anchorId", "201");
		point.put("directionCode", "LEFT");
		point.put("distanceCode", "M5");
		point.put("tags", List.of("WINDOW"));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("title", title);
		body.put("mealTime", mealTime);
		body.put("canteenId", "101");
		body.put("stallId", "201");
		body.put("capacity", capacity);
		body.put("remark", "三楼楼梯口见");
		body.put("signFoodCode", "leg");
		body.put("point", point);
		return body;
	}

	private String createParty(long ownerId, String title, int capacity) throws Exception {
		Resp r = call(post("/api/parties"), ownerId, partyBody(title, future(120), capacity));
		assertEquals(201, r.status(), String.valueOf(r.json()));
		return r.json().path("data").path("partyId").asText();
	}

	private Resp send(long userId, String partyId, Map<String, Object> body) throws Exception {
		return call(post("/api/parties/" + partyId + "/messages"), userId, body);
	}

	private Map<String, Object> quick(String clientMsgId, String phraseCode) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("clientMsgId", clientMsgId);
		body.put("messageKind", "QUICK");
		body.put("phraseCode", phraseCode);
		body.put("phraseVersion", 1);
		return body;
	}

	private Resp join(long userId, String partyId, String stallId) throws Exception {
		Map<String, Object> body = stallId == null ? null : Map.of("stallId", stallId);
		return call(post("/api/parties/" + partyId + "/members"), userId, body);
	}

	private JsonNode sessionOf(long userId, String partyId) throws Exception {
		Resp r = call(get("/api/me/chat-sessions?page=1&pageSize=50"), userId, null);
		assertEquals(200, r.status());
		for (JsonNode item : r.json().path("data").path("list")) {
			if (partyId.equals(item.path("partyId").asText())) {
				return item;
			}
		}
		return null;
	}

	// ==================== 登录 / 认证 ====================

	@Test
	void phoneCodeLoginCreatesAccountAndRateLimits() throws Exception {
		Resp code = call(post("/api/auth/phone/code"), 0, Map.of("phone", "13800001111"));
		assertEquals(200, code.status());
		assertFalse(code.json().path("data").path("expiresAt").asText().isBlank());

		Resp again = call(post("/api/auth/phone/code"), 0, Map.of("phone", "13800001111"));
		assertEquals(429, again.status());
		assertEquals("PHONE_CODE_RATE_LIMITED", again.json().path("code").asText());

		Resp login = call(post("/api/auth/phone/login"), 0, Map.of("phone", "13800001111", "code", "123456"));
		assertEquals(200, login.status());
		String token = login.json().path("data").path("token").asText();
		assertFalse(token.isBlank());
		assertEquals("Bearer", login.json().path("data").path("tokenType").asText());
		String userId = login.json().path("data").path("userId").asText();
		assertEquals("UNVERIFIED", login.json().path("data").path("identity").path("verifyStatus").asText());

		Resp profile = call(get("/api/me/profile").header("Authorization", "Bearer " + token), 0, null);
		assertEquals(200, profile.status());
		assertEquals("新饭搭子", profile.json().path("data").path("nickname").asText());
		assertEquals(100, profile.json().path("data").path("creditScore").asInt());

		// 验证码错误不消费验证码，随后用正确验证码仍能登录
		call(post("/api/auth/phone/code"), 0, Map.of("phone", "13900002222"));
		Resp bad = call(post("/api/auth/phone/login"), 0, Map.of("phone", "13900002222", "code", "000000"));
		assertEquals(400, bad.status());
		assertEquals("PHONE_CODE_INVALID", bad.json().path("code").asText());
		Resp ok = call(post("/api/auth/phone/login"), 0, Map.of("phone", "13900002222", "code", "123456"));
		assertEquals(200, ok.status());
		assertNotEquals(userId, ok.json().path("data").path("userId").asText());
	}

	@Test
	void campusVerificationSubmitAndAdminReview() throws Exception {
		jdbc.update("INSERT INTO food_image(object_key,owner_id,purpose,mime,content) VALUES(?,4,'CARD','image/png',?)","certs/4.jpg",new byte[]{1});
        Map<String, Object> submit = Map.of(
				"documentType", "STUDENT_ID",
				"schoolName", "深圳大学",
				"documentObjectKey", "certs/4.jpg");
		Resp r = call(post("/api/me/campus-verification"), 4, submit);
		assertEquals(200, r.status(), String.valueOf(r.json()));
		assertEquals("PENDING", r.json().path("data").path("status").asText());
		String requestId = r.json().path("data").path("requestId").asText();

		Resp again = call(post("/api/me/campus-verification"), 4, submit);
		assertEquals(409, again.status());
		assertEquals("VERIFICATION_PENDING", again.json().path("code").asText());

		Resp profile = call(get("/api/me/profile"), 4, null);
		assertEquals("PENDING", profile.json().path("data").path("verifyStatus").asText());
		assertEquals(requestId, profile.json().path("data").path("verification").path("requestId").asText());

		// 非管理员不能审核
		Resp forbidden = call(post("/api/admin/campus-verifications/" + requestId + "/review"), 1, Map.of("decision", "APPROVED"));
		assertEquals(403, forbidden.status());

		Resp review = call(post("/api/admin/campus-verifications/" + requestId + "/review"), 5, Map.of("decision", "APPROVED"));
		assertEquals(200, review.status(), String.valueOf(review.json()));
		assertEquals("APPROVED", review.json().path("data").path("status").asText());

		Resp identity = call(get("/api/me/identity"), 4, null);
		assertEquals("APPROVED", identity.json().path("data").path("verifyStatus").asText());

		Resp notices = call(get("/api/me/notifications"), 4, null);
		boolean found = false;
		for (JsonNode n : notices.json().path("data").path("list")) {
			if ("CERT_RESULT".equals(n.path("type").asText())) {
				found = true;
				assertTrue(n.path("readAt").isNull());
			}
		}
		assertTrue(found, "应给申请人写入认证结果站内通知");
	}

	// ==================== 食堂字典 ====================

	@Test
	void canteenStallsFacilitiesAndFloors() throws Exception {
		Resp canteens = call(get("/api/canteens"), 1, null);
		assertEquals(200, canteens.status());
		assertEquals(2, canteens.json().path("data").path("total").asInt());

		Resp stalls = call(get("/api/canteens/101/stalls"), 1, null);
		assertEquals(3, stalls.json().path("data").path("total").asInt());
		List<String> stallIds = new ArrayList<>();
		stalls.json().path("data").path("list").forEach(n -> stallIds.add(n.path("stallId").asText()));
		assertTrue(stallIds.containsAll(List.of("201", "202", "203")));

		Resp floorStalls = call(get("/api/canteens/101/stalls?floorLabel=三楼"), 1, null);
		assertEquals(2, floorStalls.json().path("data").path("total").asInt());

		Resp facilities = call(get("/api/canteens/101/facilities"), 1, null);
		assertEquals(2, facilities.json().path("data").path("total").asInt());

		Resp floors = call(get("/api/canteens/101/floors"), 1, null);
		assertEquals("二楼", floors.json().path("data").path("floors").get(0).asText());
		assertEquals("三楼", floors.json().path("data").path("floors").get(1).asText());

		Resp missing = call(get("/api/canteens/999/stalls"), 1, null);
		assertEquals(404, missing.status());
		assertEquals("CANTEEN_NOT_FOUND", missing.json().path("code").asText());
	}

	// ==================== 发起饭局 / 集合牌 / 约定点 ====================

	@Test
	void createPartyAllocatesSignNoAndSavesAgreedPoint() throws Exception {
		Resp first = call(post("/api/parties"), 1, partyBody("周五一起吃鸡腿", future(120), 4));
		assertEquals(201, first.status(), String.valueOf(first.json()));
		JsonNode d = first.json().path("data");
		assertEquals("RECRUITING", d.path("status").asText());
		assertEquals("000", d.path("sign").path("no").asText());
		assertEquals("leg", d.path("sign").path("foodCode").asText());
		assertTrue(d.path("sign").path("active").asBoolean());
		assertEquals("香酥鸡腿窗口", d.path("point").path("anchorName").asText());
		assertTrue(d.path("point").path("label").asText().contains("三楼"));
		assertEquals(1, d.path("memberCount").asInt());
		assertEquals(1, d.path("members").size());
		assertEquals("OWNER", d.path("members").get(0).path("role").asText());
		assertEquals(1, d.path("windows").size());
		assertTrue(d.path("viewer").path("isMember").asBoolean());
		assertTrue(d.path("viewer").path("isOwner").asBoolean());
		assertEquals(0, d.path("viewer").path("unreadCount").asInt());
		assertEquals(0, d.path("chatLastSeq").asLong());

		Resp second = call(post("/api/parties"), 2, partyBody("王沐晨的饭局", future(180), 4));
		assertEquals(201, second.status());
		assertEquals("001", second.json().path("data").path("sign").path("no").asText());

		// 参照物楼层不一致 -> 400，错误定位到 point.anchorId
		Map<String, Object> badBody = partyBody("错位参照", future(120), 4);
		@SuppressWarnings("unchecked")
		Map<String, Object> badPoint = new LinkedHashMap<>((Map<String, Object>) badBody.get("point"));
		badPoint.put("floorLabel", "二楼");
		badBody.put("point", badPoint);
		Resp bad = call(post("/api/parties"), 1, badBody);
		assertEquals(400, bad.status());
		assertEquals("VALIDATION_FAILED", bad.json().path("code").asText());
		assertEquals("point.anchorId", bad.json().path("data").path("errors").get(0).path("field").asText());

		// 未认证用户不能发起
		Resp unverified = call(post("/api/parties"), 4, partyBody("未认证", future(120), 4));
		assertEquals(403, unverified.status());

		// 开饭时间必须晚于当前
		Resp past = call(post("/api/parties"), 1, partyBody("过去时间", Dates.format(Dates.now().minusMinutes(10)), 4));
		assertEquals(400, past.status());
	}

	@Test
	void detailHidesSignFromNonMemberUntilJoin() throws Exception {
		String partyId = createParty(2, "王沐晨的饭局", 4);
		Resp detail = call(get("/api/parties/" + partyId), 1, null);
		assertEquals(200, detail.status());
		assertTrue(detail.json().path("data").path("sign").isMissingNode() || detail.json().path("data").path("sign").isNull());
		assertFalse(detail.json().path("data").path("viewer").path("isMember").asBoolean());

		Resp join = join(1, partyId, "201");
		assertEquals(201, join.status(), String.valueOf(join.json()));
		Resp memberDetail = call(get("/api/parties/" + partyId), 1, null);
		assertEquals("000", memberDetail.json().path("data").path("sign").path("no").asText());
		assertTrue(memberDetail.json().path("data").path("viewer").path("isMember").asBoolean());

		Resp list = call(get("/api/parties?page=1&pageSize=20&onlyRecruiting=true"), 1, null);
		assertEquals(200, list.status());
		assertTrue(list.json().path("data").path("total").asInt() >= 1);
		JsonNode item = list.json().path("data").path("list").get(0);
		assertEquals(partyId, item.path("partyId").asText());
		assertEquals("王沐晨的饭局", item.path("title").asText());
		assertEquals("荔山食堂", item.path("canteenName").asText());
		assertEquals("2", item.path("owner").path("userId").asText());

		Resp created = call(get("/api/me/parties/created"), 2, null);
		assertEquals(partyId, created.json().path("data").path("list").get(0).path("partyId").asText());
		assertTrue(created.json().path("data").path("list").get(0).path("canCancel").asBoolean());
	}

	@Test
	void joinFullExitAndRejoinRules() throws Exception {
		String partyId = createParty(2, "满员测试", 3);
		Resp j1 = join(1, partyId, "201");
		assertEquals(201, j1.status(), String.valueOf(j1.json()));
		assertEquals("RECRUITING", j1.json().path("data").path("status").asText());
		assertEquals(2, j1.json().path("data").path("memberCount").asInt());
		assertEquals("MEMBER", j1.json().path("data").path("role").asText());
		assertEquals(1, j1.json().path("data").path("membershipVersion").asLong());

		Resp dup = join(1, partyId, "201");
		assertEquals(409, dup.status());
		assertEquals("ALREADY_JOINED", dup.json().path("code").asText());

		Resp j2 = join(3, partyId, "201");
		assertEquals(201, j2.status());
		assertEquals("FULL", j2.json().path("data").path("status").asText());
		assertEquals(3, j2.json().path("data").path("memberCount").asInt());

		Resp full = join(7, partyId, "201");
		assertEquals(409, full.status());
		assertEquals("PARTY_FULL", full.json().path("code").asText());

		Resp ownerExit = call(delete("/api/parties/" + partyId + "/members/me"), 2, null);
		assertEquals(409, ownerExit.status());
		assertEquals("OWNER_CANNOT_QUIT", ownerExit.json().path("code").asText());

		Resp exit = call(delete("/api/parties/" + partyId + "/members/me"), 1, null);
		assertEquals(200, exit.status());
		assertEquals("RECRUITING", exit.json().path("data").path("status").asText());
		assertEquals(2, exit.json().path("data").path("memberCount").asInt());
		assertFalse(exit.json().path("data").path("lateExitRecorded").asBoolean());
		assertEquals("EARLY", exit.json().path("data").path("lastExitKind").asText());

		Resp rejoin = join(1, partyId, "201");
		assertEquals(201, rejoin.status());
		assertEquals(2, rejoin.json().path("data").path("membershipVersion").asLong());

		Resp banned = join(6, partyId, "201");
		assertEquals(403, banned.status());
		Resp unverified = join(4, partyId, "201");
		assertEquals(403, unverified.status());
	}

	@Test
	void cancelReleasesSignAndNotifiesMembers() throws Exception {
		String partyId = createParty(1, "取消测试", 4);
		String current = "/api/me/parties/joined?includeHistory=false";
		assertEquals(partyId, call(get(current), 1, null).json().at("/data/list/0/partyId").asText());
		assertEquals(201, join(2, partyId, "201").status());

		Resp notOwner = call(post("/api/parties/" + partyId + "/cancel"), 2, null);
		assertEquals(403, notOwner.status());

		Resp cancel = call(post("/api/parties/" + partyId + "/cancel"), 1, null);
		assertEquals(200, cancel.status());
		assertEquals("CANCELLED", cancel.json().path("data").path("status").asText());
		assertEquals(0, call(get(current), 1, null).json().at("/data/list").size());
		assertEquals(0, call(get(current), 2, null).json().at("/data/list").size());
		assertEquals(2, cancel.json().path("data").path("memberCount").asInt());

		Resp detail = call(get("/api/parties/" + partyId), 1, null);
		assertEquals("CANCELLED", detail.json().path("data").path("status").asText());
		assertTrue(detail.json().path("data").path("sign").isNull());

		// 编号已释放，新饭局重新拿到 000
		String next = createParty(3, "取消后新局", 4);
		Resp nextDetail = call(get("/api/parties/" + next), 3, null);
		assertEquals("000", nextDetail.json().path("data").path("sign").path("no").asText());

		Resp notices = call(get("/api/me/notifications"), 2, null);
		boolean cancelled = false;
		for (JsonNode n : notices.json().path("data").path("list")) {
			if ("PARTY_CANCELLED".equals(n.path("type").asText())) {
				cancelled = true;
			}
		}
		assertTrue(cancelled, "被取消成员应收到站内通知");

		Resp send = send(1, partyId, quick("c1", "G1_0"));
		assertEquals(410, send.status());
		assertEquals("CHAT_CLOSED", send.json().path("code").asText());
	}

	// ==================== 候选窗口 ====================

	@Test
	void windowsAddAndSelect() throws Exception {
		String partyId = createParty(1, "窗口测试", 4);
		Resp add = call(post("/api/parties/" + partyId + "/windows"), 2, Map.of("stallId", "202"));
		assertEquals(201, add.status(), String.valueOf(add.json()));
		assertEquals("202", add.json().path("data").path("stallId").asText());

		Resp badAdd = call(post("/api/parties/" + partyId + "/windows"), 2, Map.of("stallId", "204"));
		assertEquals(400, badAdd.status());

		Resp badJoin = join(2, partyId, "205");
		assertEquals(400, badJoin.status());

		Resp join = join(2, partyId, "202");
		assertEquals(201, join.status(), String.valueOf(join.json()));

		Resp notCandidate = call(put("/api/parties/" + partyId + "/members/me/window"), 2, Map.of("stallId", "203"));
		assertEquals(409, notCandidate.status());
		assertEquals("WINDOW_NOT_IN_PARTY", notCandidate.json().path("code").asText());

		// 跨食堂/停用窗口不是本局候选窗口：选择时统一返回 409 WINDOW_NOT_IN_PARTY
		Resp crossCanteen = call(put("/api/parties/" + partyId + "/members/me/window"), 2, Map.of("stallId", "204"));
		assertEquals(409, crossCanteen.status());
		assertEquals("WINDOW_NOT_IN_PARTY", crossCanteen.json().path("code").asText());
		Resp disabledStall = call(put("/api/parties/" + partyId + "/members/me/window"), 2, Map.of("stallId", "205"));
		assertEquals(409, disabledStall.status());
		assertEquals("WINDOW_NOT_IN_PARTY", disabledStall.json().path("code").asText());

		assertEquals(201, call(post("/api/parties/" + partyId + "/windows"), 1, Map.of("stallId", "203")).status());
		Resp select = call(put("/api/parties/" + partyId + "/members/me/window"), 2, Map.of("stallId", "203"));
		assertEquals(200, select.status());
		assertEquals("203", select.json().path("data").path("stallId").asText());

		Resp detail = call(get("/api/parties/" + partyId), 2, null);
		JsonNode members = detail.json().path("data").path("members");
		boolean found = false;
		for (JsonNode m : members) {
			if ("2".equals(m.path("userId").asText())) {
				found = true;
				assertEquals("203", m.path("selectedStallId").asText());
			}
		}
		assertTrue(found);
	}

	// ==================== 快捷群聊 / 去重 / 未读 ====================

	@Test
	void chatSendDedupeLocationAndUnreadCursor() throws Exception {
		String partyId = createParty(2, "群聊测试", 4);
		assertEquals(201, join(1, partyId, "201").status());

		Resp m1 = send(1, partyId, quick("m1", "G1_0"));
		assertEquals(201, m1.status(), String.valueOf(m1.json()));
		assertEquals("1", m1.json().path("data").path("seq").asText());
		assertEquals("WRITTEN", m1.json().path("data").path("deliveryStatus").asText());
		assertEquals("m1", m1.json().path("data").path("clientMsgId").asText());

		Resp replay = send(1, partyId, quick("m1", "G1_0"));
		assertEquals(200, replay.status());
		assertEquals("1", replay.json().path("data").path("seq").asText());

		Resp conflict = send(1, partyId, quick("m1", "G4_0"));
		assertEquals(409, conflict.status());
		assertEquals("MESSAGE_ID_CONFLICT", conflict.json().path("code").asText());

		Resp m2 = send(1, partyId, Map.of("clientMsgId", "m2", "messageKind", "LATE", "lateMinutes", 5));
		assertEquals(201, m2.status(), String.valueOf(m2.json()));
		assertEquals("2", m2.json().path("data").path("seq").asText());

		Map<String, Object> loc = new LinkedHashMap<>();
		loc.put("floorLabel", "三楼");
		loc.put("anchorKind", "FACILITY");
		loc.put("anchorId", "301");
		loc.put("directionCode", "FRONT");
		loc.put("distanceCode", "NEAR");
		loc.put("tags", List.of("WALL"));
		Resp m3 = send(1, partyId, Map.of("clientMsgId", "m3", "messageKind", "LOCATION", "location", loc));
		assertEquals(201, m3.status(), String.valueOf(m3.json()));
		assertEquals("3", m3.json().path("data").path("seq").asText());

		Resp page = call(get("/api/parties/" + partyId + "/messages"), 2, null);
		assertEquals(200, page.status());
		JsonNode data = page.json().path("data");
		assertEquals("READ_WRITE", data.path("mode").asText());
		assertEquals(1, data.path("membershipVersion").asLong());
		assertEquals(3, data.path("list").size());
		assertEquals("我在集合点", data.path("list").get(0).path("content").asText());
		assertEquals("QUICK", data.path("list").get(0).path("messageKind").asText());
		assertEquals("我可能会迟到 5 分钟", data.path("list").get(1).path("content").asText());
		assertEquals("LOCATION", data.path("list").get(2).path("messageKind").asText());
		assertTrue(data.path("list").get(2).path("content").asText().contains("分享了位置"));
		assertEquals("楼梯口", data.path("list").get(2).path("location").path("anchorName").asText());
		assertFalse(data.path("list").get(0).path("isOwn").asBoolean());
		assertTrue(data.path("list").get(0).path("clientMsgId").isNull());
		assertFalse(data.path("hasMore").asBoolean());

		// 游标：afterSeq=1 取更新的 2 条；beforeSeq=3 取更早的 2 条
		Resp after = call(get("/api/parties/" + partyId + "/messages?afterSeq=1"), 2, null);
		assertEquals(2, after.json().path("data").path("list").size());
		assertEquals("2", after.json().path("data").path("list").get(0).path("seq").asText());
		Resp before = call(get("/api/parties/" + partyId + "/messages?beforeSeq=3"), 2, null);
		assertEquals(2, before.json().path("data").path("list").size());
		assertEquals("1", before.json().path("data").path("list").get(0).path("seq").asText());

		// 回执查询
		Resp receipt = call(get("/api/parties/" + partyId + "/messages/requests/m2"), 1, null);
		assertEquals(200, receipt.status());
		assertEquals("2", receipt.json().path("data").path("seq").asText());

		// 未读：成员 2 加入后收到 3 条他人消息
		JsonNode session = sessionOf(2, partyId);
		assertNotNull(session);
		assertEquals(3, session.path("unreadCount").asInt());
		assertTrue(session.path("lastMessagePreview").asText().contains("分享了位置"));
		assertEquals("READ_WRITE", session.path("mode").asText());

		// 已读游标：单调不减、不超过末序号、参与版本必须一致
		Resp read = call(put("/api/parties/" + partyId + "/messages/read-state"), 2, Map.of("membershipVersion", "1", "readSeq", "3"));
		assertEquals(200, read.status(), String.valueOf(read.json()));
		assertEquals(3, read.json().path("data").path("lastReadSeq").asLong());
		assertEquals(0, read.json().path("data").path("unreadCount").asInt());
		Resp readDown = call(put("/api/parties/" + partyId + "/messages/read-state"), 2, Map.of("membershipVersion", "1", "readSeq", "1"));
		assertEquals(3, readDown.json().path("data").path("lastReadSeq").asLong());
		Resp readOver = call(put("/api/parties/" + partyId + "/messages/read-state"), 2, Map.of("membershipVersion", "1", "readSeq", "99"));
		assertEquals(3, readOver.json().path("data").path("lastReadSeq").asLong());
		Resp readOldVersion = call(put("/api/parties/" + partyId + "/messages/read-state"), 2, Map.of("membershipVersion", "2", "readSeq", "3"));
		assertEquals(409, readOldVersion.status());
		assertEquals("MEMBERSHIP_VERSION_MISMATCH", readOldVersion.json().path("code").asText());

		assertEquals(0, sessionOf(2, partyId).path("unreadCount").asInt());
	}

	@Test
	void joinBoundaryHidesEarlierMessagesAndCheckinStateMachine() throws Exception {
		String partyId = createParty(2, "加入边界测试", 4);
		assertEquals(201, send(2, partyId, quick("b1", "G4_0")).status());

		Resp j = join(1, partyId, "201");
		assertEquals(201, j.status());
		assertEquals(1, j.json().path("data").path("chatJoinSeq").asLong());
		assertEquals(1, j.json().path("data").path("lastReadSeq").asLong());

		Resp page = call(get("/api/parties/" + partyId + "/messages"), 1, null);
		assertEquals(0, page.json().path("data").path("list").size());
		assertEquals(0, sessionOf(1, partyId).path("unreadCount").asInt());

		// 出发：首次 201；同号重放 200；新请求号重复报到仍返回原消息、不新增 seq
		Resp depart = send(1, partyId, Map.of("clientMsgId", "d1", "messageKind", "DEPART"));
		assertEquals(201, depart.status(), String.valueOf(depart.json()));
		assertEquals("2", depart.json().path("data").path("seq").asText());
		Resp departReplay = send(1, partyId, Map.of("clientMsgId", "d1", "messageKind", "DEPART"));
		assertEquals(200, departReplay.status());
		assertEquals("2", departReplay.json().path("data").path("seq").asText());
		Resp departAgain = send(1, partyId, Map.of("clientMsgId", "d2", "messageKind", "DEPART"));
		assertEquals(200, departAgain.status());
		assertEquals("2", departAgain.json().path("data").path("seq").asText());

		Resp arrive = send(1, partyId, Map.of("clientMsgId", "a1", "messageKind", "ARRIVE"));
		assertEquals(201, arrive.status());
		assertEquals("3", arrive.json().path("data").path("seq").asText());

		Resp back = send(1, partyId, Map.of("clientMsgId", "d3", "messageKind", "DEPART"));
		assertEquals(409, back.status());
		assertEquals("CHECKIN_STATE_CONFLICT", back.json().path("code").asText());

		Resp detail = call(get("/api/parties/" + partyId), 1, null);
		assertFalse(detail.json().path("data").path("viewer").path("departedAt").isNull());
		assertFalse(detail.json().path("data").path("viewer").path("arrivedAt").isNull());
		assertEquals(3, detail.json().path("data").path("chatLastSeq").asLong());

		// 退出后失去会话读写权
		assertEquals(200, call(delete("/api/parties/" + partyId + "/members/me"), 1, null).status());
		Resp afterExit = call(get("/api/parties/" + partyId + "/messages"), 1, null);
		assertEquals(403, afterExit.status());
		assertEquals("NOT_PARTY_MEMBER", afterExit.json().path("code").asText());
		Resp sendAfterExit = send(1, partyId, quick("x1", "G4_0"));
		assertEquals(403, sendAfterExit.status());

		// 重入：轮次 +1，游标重置为本局末序号
		Resp rejoin = join(1, partyId, "201");
		assertEquals(201, rejoin.status());
		assertEquals(2, rejoin.json().path("data").path("membershipVersion").asLong());
		assertEquals(3, rejoin.json().path("data").path("chatJoinSeq").asLong());
		assertEquals(3, rejoin.json().path("data").path("lastReadSeq").asLong());
	}

	// ==================== 座位置顶 ====================

	@Test
	void seatPinOnlyOwnerAndOnlyLocationMessage() throws Exception {
		String partyId = createParty(2, "置顶测试", 4);
		assertEquals(201, join(1, partyId, "201").status());
		assertEquals(201, send(2, partyId, quick("p1", "G4_0")).status());
		Map<String, Object> loc = new LinkedHashMap<>();
		loc.put("floorLabel", "三楼");
		loc.put("anchorKind", "FACILITY");
		loc.put("anchorId", "301");
		loc.put("directionCode", "FRONT");
		loc.put("distanceCode", "M5");
		loc.put("tags", List.of("WALL"));
		Resp m2 = send(2, partyId, Map.of("clientMsgId", "p2", "messageKind", "LOCATION", "location", loc));
		assertEquals(201, m2.status());
		assertEquals("2", m2.json().path("data").path("seq").asText());

		Resp notOwner = call(put("/api/parties/" + partyId + "/seat-pin"), 1, Map.of("messageSeq", "2"));
		assertEquals(403, notOwner.status());
		assertEquals("NOT_PARTY_OWNER", notOwner.json().path("code").asText());

		Resp notLocation = call(put("/api/parties/" + partyId + "/seat-pin"), 2, Map.of("messageSeq", "1"));
		assertEquals(400, notLocation.status());
		assertEquals("SEAT_PIN_TARGET_INVALID", notLocation.json().path("code").asText());

		Resp missing = call(put("/api/parties/" + partyId + "/seat-pin"), 2, Map.of("messageSeq", "999"));
		assertEquals(404, missing.status());
		assertEquals("MESSAGE_NOT_FOUND", missing.json().path("code").asText());

		Resp pin = call(put("/api/parties/" + partyId + "/seat-pin"), 2, Map.of("messageSeq", "2"));
		assertEquals(200, pin.status(), String.valueOf(pin.json()));
		assertEquals("2", pin.json().path("data").path("messageSeq").asText());
		assertEquals("楼梯口", pin.json().path("data").path("point").path("anchorName").asText());
		assertEquals("2", pin.json().path("data").path("pinnedBy").asText());

		Resp detail = call(get("/api/parties/" + partyId), 1, null);
		assertEquals("2", detail.json().path("data").path("pin").path("messageSeq").asText());
		assertEquals("楼梯口", detail.json().path("data").path("pin").path("point").path("anchorName").asText());

		// 非成员看不到集合牌、置顶座位与成员进度
		Resp nonMember = call(get("/api/parties/" + partyId), 3, null);
		assertEquals(200, nonMember.status());
		assertTrue(nonMember.json().path("data").path("sign").isNull());
		assertTrue(nonMember.json().path("data").path("pin").isNull());
		assertTrue(nonMember.json().path("data").path("members").get(0).path("departedAt").isNull());

		Resp notOwnerUnpin = call(delete("/api/parties/" + partyId + "/seat-pin"), 1, null);
		assertEquals(403, notOwnerUnpin.status());
		Resp unpin = call(delete("/api/parties/" + partyId + "/seat-pin"), 2, null);
		assertEquals(200, unpin.status());
		assertTrue(unpin.json().path("data").path("removed").asBoolean());
		Resp detail2 = call(get("/api/parties/" + partyId), 1, null);
		assertTrue(detail2.json().path("data").path("pin").isNull());
	}

	// ==================== 站内提醒 / 定时任务 ====================

	@Test
	void reminderSettingDeliveryAndFinishScheduler() throws Exception {
		String partyId = createParty(1, "提醒测试", 4);
		assertEquals(201, join(2, partyId, "201").status());

		Resp set = call(put("/api/parties/" + partyId + "/reminder"), 2, Map.of("minutes", 10));
		assertEquals(200, set.status(), String.valueOf(set.json()));
		assertEquals(10, set.json().path("data").path("minutes").asInt());
		assertEquals(1, set.json().path("data").path("reminderConfigVersion").asLong());

		Resp get = call(get("/api/parties/" + partyId + "/meal-reminder"), 2, null);
		assertEquals(200, get.status());
		assertEquals(10, get.json().path("data").path("minutes").asInt());

		Resp invalid = call(put("/api/parties/" + partyId + "/reminder"), 2, Map.of("minutes", 15));
		assertEquals(400, invalid.status());
		assertEquals("REMINDER_INVALID", invalid.json().path("code").asText());

		Resp nonMember = call(get("/api/parties/" + partyId + "/meal-reminder"), 3, null);
		assertEquals(403, nonMember.status());

		// 把开饭时间改到 5 分钟后，触发 10 分钟提醒
		LocalDateTime now = Dates.now();
		jdbc.update("UPDATE party SET meal_time = ? WHERE id = ?",
				Timestamp.valueOf(now.plusMinutes(5)), Long.parseLong(partyId));
		reminderService.deliverDue(now);
		reminderService.deliverDue(now);
		Integer reminderCount = jdbc.queryForObject(
				"SELECT COUNT(*) FROM system_notification WHERE recipient_id = 2 AND party_id = ? AND type = 'MEAL_REMINDER'",
				Integer.class, Long.parseLong(partyId));
		assertEquals(1, reminderCount, "同一提醒事件只写一条站内通知");

		Resp notices = call(get("/api/me/notifications"), 2, null);
		String reminderId = null;
		boolean reminderFound = false;
		for (JsonNode n : notices.json().path("data").path("list")) {
			if ("MEAL_REMINDER".equals(n.path("type").asText())) {
				reminderFound = true;
				reminderId = n.path("notificationId").asText();
				assertTrue(n.path("title").asText().contains("离开饭还有"));
				assertTrue(n.path("readAt").isNull());
			}
		}
		assertTrue(reminderFound);
		String popup = "/api/me/notifications/" + reminderId + "/popup-handled";
		assertEquals(404, call(put(popup), 1, null).status());
		JsonNode handled = call(put(popup), 2, null).json().path("data");
		assertTrue(handled.path("readAt").isNull());
		assertTrue(handled.path("popupHandledAt").isTextual());
		assertEquals(handled, call(put(popup), 2, null).json().path("data"));
		Resp read = call(put("/api/me/notifications/" + reminderId + "/read"), 2, null);
		assertEquals(200, read.status());
		assertFalse(read.json().path("data").path("readAt").isNull());

		// 加入通知给了发起人
		Resp ownerNotices = call(get("/api/me/notifications"), 1, null);
		boolean joined = false;
		for (JsonNode n : ownerNotices.json().path("data").path("list")) {
			if ("MEMBER_JOINED".equals(n.path("type").asText())) {
				joined = true;
			}
		}
		assertTrue(joined);

		// 到点结束：状态 4、集合牌释放、群聊只读；结束后超过 24 小时群聊关闭
		LocalDateTime finishTime = Dates.now().minusMinutes(76);
		jdbc.update("UPDATE party SET meal_time = ?, status = 1, sign_no = '001', sign_active = 1 WHERE id = ?",
				Timestamp.valueOf(finishTime), Long.parseLong(partyId));
		int finished = schedulerService.finishExpired(Dates.now());
		assertTrue(finished >= 1);
		Resp detail = call(get("/api/parties/" + partyId), 1, null);
		assertEquals("FINISHED", detail.json().path("data").path("status").asText());
		assertTrue(detail.json().path("data").path("sign").isNull());
		Integer released = jdbc.queryForObject("SELECT COUNT(*) FROM party WHERE id = ? AND sign_no IS NULL AND sign_active IS NULL",
				Integer.class, Long.parseLong(partyId));
		assertEquals(1, released);

		Resp readOnly = call(get("/api/parties/" + partyId + "/messages"), 2, null);
		assertEquals(200, readOnly.status());
		assertEquals("READ_ONLY", readOnly.json().path("data").path("mode").asText());
		Resp sendAfterEnd = send(2, partyId, quick("e1", "G1_0"));
		assertEquals(409, sendAfterEnd.status());
		assertEquals("CHAT_READ_ONLY", sendAfterEnd.json().path("code").asText());

		jdbc.update("UPDATE party SET finished_at = ? WHERE id = ?",
				Timestamp.valueOf(Dates.now().minusHours(25)), Long.parseLong(partyId));
		Resp closed = call(get("/api/parties/" + partyId + "/messages"), 2, null);
		assertEquals(410, closed.status());
		assertEquals("CHAT_CLOSED", closed.json().path("code").asText());
	}

	@Test
	void reminderReturnsFinishedForFinishedPartyAndStartedForRunningParty() throws Exception {
		String partyId = createParty(1, "提醒错误码口径", 4);
		assertEquals(201, join(2, partyId, "201").status());

		// 开饭后、结束前：RUNNING -> PARTY_STARTED
		jdbc.update("UPDATE party SET meal_time = ? WHERE id = ?",
				Timestamp.valueOf(Dates.now().minusMinutes(5)), Long.parseLong(partyId));
		Resp running = call(put("/api/parties/" + partyId + "/reminder"), 2, Map.of("minutes", 10));
		assertEquals(409, running.status());
		assertEquals("PARTY_STARTED", running.json().path("code").asText());

		// 已结束终态：FINISHED -> PARTY_FINISHED（DEF-02）
		jdbc.update("UPDATE party SET meal_time = ?, status = 4, finished_at = ?, sign_no = NULL, sign_active = NULL WHERE id = ?",
				Timestamp.valueOf(Dates.now().minusMinutes(80)), Timestamp.valueOf(Dates.now().minusMinutes(5)),
				Long.parseLong(partyId));
		Resp finished = call(put("/api/parties/" + partyId + "/reminder"), 2, Map.of("minutes", 10));
		assertEquals(409, finished.status());
		assertEquals("PARTY_FINISHED", finished.json().path("code").asText());
	}

	@Test
	void notificationReadAtMatchesDatabaseAndIsStable() throws Exception {
		LocalDateTime now = Dates.now();
		assertEquals(0, now.getNano(), "业务时间应截断到秒，避免 MySQL DATETIME 四舍五入导致响应与库差 1 秒");
		notificationService.notify(2L, null, null, null, "TEST_NOTICE", "readat-test", "测试通知", "用于验证已读时间", now);

		Resp list = call(get("/api/me/notifications"), 2, null);
		assertEquals(200, list.status());
		String notificationId = null;
		for (JsonNode n : list.json().path("data").path("list")) {
			if ("测试通知".equals(n.path("title").asText())) {
				notificationId = n.path("notificationId").asText();
			}
		}
		assertNotNull(notificationId, "应能查到刚写入的测试通知");

		Resp read = call(put("/api/me/notifications/" + notificationId + "/read"), 2, null);
		assertEquals(200, read.status());
		String readAt = read.json().path("data").path("readAt").asText();
		assertFalse(readAt.isBlank());
		Timestamp dbReadAt = jdbc.queryForObject("SELECT read_at FROM system_notification WHERE id = ?",
				Timestamp.class, Long.parseLong(notificationId));
		assertNotNull(dbReadAt);
		assertEquals(Dates.format(dbReadAt.toLocalDateTime()), readAt, "首次已读响应的 readAt 应与库值一致（DEF-01）");

		// 重复标记：保持首次时间不变
		Resp again = call(put("/api/me/notifications/" + notificationId + "/read"), 2, null);
		assertEquals(200, again.status());
		assertEquals(readAt, again.json().path("data").path("readAt").asText());
		Timestamp dbReadAtAgain = jdbc.queryForObject("SELECT read_at FROM system_notification WHERE id = ?",
				Timestamp.class, Long.parseLong(notificationId));
		assertEquals(Dates.format(dbReadAt.toLocalDateTime()), Dates.format(dbReadAtAgain.toLocalDateTime()));
	}

	@Test
	void windowAddPermissionsBeforeAndAfterFull() throws Exception {
		String partyId = createParty(1, "窗口权限口径", 2);

		// 未满员：任意已登录且认证通过的用户都可以添加候选窗口（前端 mock 的“先选窗口再报名”流程，OBS-01 确认保留）
		Resp openAdd = call(post("/api/parties/" + partyId + "/windows"), 3, Map.of("stallId", "202"));
		assertEquals(201, openAdd.status(), String.valueOf(openAdd.json()));
		assertEquals("3", openAdd.json().path("data").path("addedByUserId").asText());

		assertEquals(201, join(2, partyId, "201").status());

		// 满员后非成员不能再调整
		Resp blocked = call(post("/api/parties/" + partyId + "/windows"), 3, Map.of("stallId", "203"));
		assertEquals(409, blocked.status());
		assertEquals("PARTY_FULL", blocked.json().path("code").asText());

		// 满员后本局成员可以继续调整
		Resp memberAdd = call(post("/api/parties/" + partyId + "/windows"), 2, Map.of("stallId", "203"));
		assertEquals(201, memberAdd.status(), String.valueOf(memberAdd.json()));
	}

    @Test
    void scheduleBoundaryAndRelease() throws Exception {
        LocalDateTime at=Dates.now().plusDays(2).withHour(23).withMinute(55).withSecond(0).withNano(0);
        Resp first=call(post("/api/parties"),1,partyBody("首场",Dates.format(at),2));
        String id=first.json().at("/data/partyId").asText();
        assertEquals(201,first.status());
        assertEquals(201,call(post("/api/parties/"+id+"/members"),2,Map.of("stallId","201")).status());
        for(long uid:List.of(1L,2L)) {
            for(int mins:List.of(-74,0,74)) {
                Resp conflict=call(post("/api/parties"),uid,partyBody("冲突",Dates.format(at.plusMinutes(mins)),2));
                assertEquals("PARTY_TIME_CONFLICT",conflict.json().path("code").asText());
            }
        }
        assertFalse(call(get("/api/parties?onlyRecruiting=true"),3,null).json().toString().contains("首场"));
        Resp other=call(post("/api/parties"),3,partyBody("第二场",Dates.format(at.plusMinutes(1)),4));
        String url="/api/parties/"+other.json().at("/data/partyId").asText()+"/members";
        assertEquals(409,call(post(url),2,Map.of("stallId","201")).status());
        assertEquals(200,call(delete("/api/parties/"+id+"/members/me"),2,null).status());
        assertEquals(201,call(post(url),2,Map.of("stallId","201")).status());
        for(int mins:List.of(-75,75))
            assertEquals(201,call(post("/api/parties"),1,partyBody("边界",Dates.format(at.plusMinutes(mins)),2)).status());
        assertEquals(200,call(post("/api/parties/"+id+"/cancel"),1,null).status());
        assertEquals(201,call(post("/api/parties"),1,partyBody("重新发布",Dates.format(at),2)).status());
        for(String sort:List.of("soon","newest","seats"))
            assertEquals(200,call(get("/api/parties?sort="+sort+"&timeFilter=dinner"),1,null).status());
    }

    @Test
    void reviewIdempotencyAndVisibility() throws Exception {
        String url="/api/food/review";
        var form=new LinkedHashMap<String,Object>(Map.of("dishId",401,"stars",4,"text","  ","requestId","a"));
        assertEquals(400,call(post(url),1,form).status());
        form.put("text","很好吃");
        Resp first=call(post(url),1,form);
        assertEquals(200,first.status(),first.json().toString());
        String id=first.json().at("/data/reviewId").asText();
        assertEquals(id,call(post(url),1,form).json().at("/data/reviewId").asText());
        form.put("stars",5);
        assertEquals(409,call(post(url),1,form).status());
        form.put("requestId","b");
        assertEquals(200,call(post(url),1,form).status());
        assertEquals(2,call(get("/api/food/reviews/mine"),1,null).json().path("data").size());
        String dish="/api/food/dishes/401";
        assertEquals(0,call(get(dish),2,null).json().at("/data/reviews").size());
        String audit="/api/food/admin/review/"+id;
        var pass=Map.of("state","approved");
        assertEquals(403,call(post(audit),1,pass).status());
        assertEquals(200,call(post(audit),5,pass).status());
        assertEquals(409,call(post(audit),5,pass).status());
        assertEquals(1,call(get(dish),2,null).json().at("/data/reviews").size());
        assertEquals(200,call(post(audit),5,Map.of("state","hidden")).status());
        assertEquals(0,call(get(dish),2,null).json().at("/data/reviews").size());
    }

    @Test
    void photoAndCampusResubmission() throws Exception {
        var buffer=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,1),"png",buffer);
        var file=new org.springframework.mock.web.MockMultipartFile("file","test.png","image/png",buffer.toByteArray());
        var cover=org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/food/images");
        String coverKey=call(cover.file(file).param("purpose","COVER"),5,null).json().at("/data/objectKey").asText();
        assertFalse(coverKey.isBlank());
        assertEquals(200,call(post("/api/food/edit/hall/101"),5,Map.of("photo",coverKey)).status());
        assertEquals(coverKey,call(get("/api/food/menu"),2,null).json().at("/data/halls/0/cover").asText());
        var upload=org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/food/images");
        var result=call(upload.file(file).param("purpose","CARD"),1,null);
        assertEquals(200,result.status(),result.json().toString());
        String key=result.json().at("/data/objectKey").asText();
        assertEquals(404,call(get("/api/food/images/"+key),2,null).status());
        var submit=Map.of("documentType","CAMPUS_CARD","schoolName","深圳大学","documentObjectKey",key);
        assertEquals(400,call(post("/api/me/campus-verification"),2,submit).status());
        assertEquals(200,call(post("/api/me/campus-verification"),1,submit).status());
        assertEquals(403,call(get("/api/food/admin"),2,null).status());
        assertTrue(call(get("/api/food/admin"),5,null).json().toString().contains(key));
        assertEquals(200,call(post("/api/food/edit/dish/401"),5,Map.of("name","鸡腿饭","stall",201,"enabled",false)).status());
        assertEquals(404,call(get("/api/food/dishes/401"),2,null).status());
    }
}
