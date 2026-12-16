package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.dto.PartyDtos.CancelResult;
import com.szu.fandazi.dto.PartyDtos.CreatePartyRequest;
import com.szu.fandazi.dto.PartyDtos.ExitResult;
import com.szu.fandazi.dto.PartyDtos.JoinRequest;
import com.szu.fandazi.dto.PartyDtos.JoinResult;
import com.szu.fandazi.dto.PartyDtos.MemberView;
import com.szu.fandazi.dto.PartyDtos.MyCreatedItem;
import com.szu.fandazi.dto.PartyDtos.MyJoinedItem;
import com.szu.fandazi.dto.PartyDtos.OwnerView;
import com.szu.fandazi.dto.PartyDtos.PartyDetailView;
import com.szu.fandazi.dto.PartyDtos.PartyOverview;
import com.szu.fandazi.dto.PartyDtos.PinView;
import com.szu.fandazi.dto.PartyDtos.PointRequest;
import com.szu.fandazi.dto.PartyDtos.PointView;
import com.szu.fandazi.dto.PartyDtos.SignView;
import com.szu.fandazi.dto.PartyDtos.ViewerView;
import com.szu.fandazi.dto.PartyDtos.WindowAddRequest;
import com.szu.fandazi.dto.PartyDtos.WindowView;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.PartyLocation;
import com.szu.fandazi.entity.PartyMessage;
import com.szu.fandazi.entity.PartySeatPin;
import com.szu.fandazi.entity.PartyWindow;
import com.szu.fandazi.entity.Stall;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.mapper.CanteenMapper;
import com.szu.fandazi.mapper.PartyLocationMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.PartyMessageMapper;
import com.szu.fandazi.mapper.PartySeatPinMapper;
import com.szu.fandazi.mapper.PartyWindowMapper;
import com.szu.fandazi.mapper.StallMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.Ids;
import com.szu.fandazi.util.Pages;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 饭局与参与权限（集合助手版）：
 * - 发起：同事务写饭局、集合牌编号、发起人参与记录、初始候选窗口、唯一约定集合点；
 * - 参与：当前成员以 user_party_record.left_at IS NULL 为准；
 * - 集合牌：同食堂 000-999 编号在有效牌中唯一；取消/结束释放；
 * - 权限：只有「账号正常 + 校园认证通过」才能发起/加入/调整；
 *   牌号与位置数据仅当前成员可见。
 */
@Service
@RequiredArgsConstructor
public class PartyService {

	/** 开饭后多久算结束（分钟） */
	private static final int END_AFTER_MINUTES = PartyLifecycle.END_AFTER_MINUTES;
	private static final int MIN_CAPACITY = 2;
	private static final int MAX_CAPACITY = 6;

	private final PartyMapper partyMapper;
	private final PartyWindowMapper windowMapper;
	private final UserPartyRecordMapper recordMapper;
	private final PartyLocationMapper locationMapper;
	private final PartySeatPinMapper seatPinMapper;
	private final PartyMessageMapper messageMapper;
	private final UserMapper userMapper;
	private final CanteenMapper canteenMapper;
	private final StallMapper stallMapper;
	private final PermissionService permissionService;
	private final LocationService locationService;
	private final NotificationService notificationService;

	// ==================== 发起饭局 ====================

	/**
	 * 发起饭局：校验字段 → 锁食堂分配集合牌编号 → 一次事务写五条记录。
	 */
	@Transactional(rollbackFor = Exception.class)
	public PartyDetailView create(Long userId, CreatePartyRequest request) {
		// 同一用户的发起和加入先锁同一行，再建立事务读快照。
        userMapper.selectForUpdate(userId);
        User owner = permissionService.requireEligible(userId);
		LocalDateTime now = Dates.now();

		String title = requireText(request.title(), "title", 24, "饭局名称");
		String signFoodCode = requireText(request.signFoodCode(), "signFoodCode", 24, "集合牌图案代码");
		String remark = request.remark() == null ? null : request.remark().trim();
		if (remark != null && remark.codePointCount(0, remark.length()) > 255) {
			throw BizException.fieldError("remark", "OUT_OF_RANGE", "备注最长 255 字");
		}
		LocalDateTime mealTime;
		try {
			mealTime = Dates.parse(request.mealTime());
		} catch (IllegalArgumentException e) {
			throw BizException.fieldError("mealTime", "INVALID_FORMAT", e.getMessage());
		}
		if (!mealTime.isAfter(now)) {
			throw BizException.fieldError("mealTime", "NOT_FUTURE", "开饭时间必须晚于当前时间");
		}
		Integer capacity = request.capacity();
		if (capacity == null || capacity < MIN_CAPACITY || capacity > MAX_CAPACITY) {
			throw BizException.fieldError("capacity", "OUT_OF_RANGE", "人数上限应为 2 到 6 人");
		}
		Long canteenId = Ids.parseBody(request.canteenId(), "canteenId");
		Long stallId = Ids.parseBody(request.stallId(), "stallId");


        // 校验食堂/窗口/约定点
		Canteen canteen = canteenMapper.selectForUpdate(canteenId);
		if (canteen == null || !Integer.valueOf(1).equals(canteen.getEnabled())) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.CANTEEN_NOT_FOUND, "食堂不存在或已停用");
		}
		Stall diningStall = stallMapper.selectById(stallId);
		if (diningStall == null || !Integer.valueOf(1).equals(diningStall.getEnabled())
				|| !canteenId.equals(diningStall.getCanteenId())) {
			throw BizException.fieldError("stallId", "INVALID_FORMAT", "所选窗口不存在、已停用或不属于该食堂");
		}
		PointRequest point = request.point();
		LocationService.ResolvedPoint agreedPoint = locationService.resolve(
				canteenId, point.floorLabel(), point.anchorKind(), point.anchorId(),
				point.directionCode(), point.distanceCode(), point.tags(), "point");

		// 集合牌编号：同食堂有效牌内 000-999 取最小可用（已持有食堂行锁）
		checkSchedule(userId, mealTime);
        String signNo = allocateSignNo(canteenId);

		Party party = new Party();
		party.setOwnerId(owner.getId());
		party.setTitle(title);
		party.setMealTime(mealTime);
		party.setCanteenId(canteenId);
		party.setSignFoodCode(signFoodCode);
		party.setSignNo(signNo);
		party.setSignActive(1);
		party.setChatLastSeq(0L);
		party.setMaxCount(capacity);
		party.setRemark(remark);
		party.setStatus(PartyLifecycle.RECRUITING);
		party.setCreatedAt(now);
		partyMapper.insert(party);

		// 初始候选窗口（user_party_record.selected_stall_id 外键引用它，必须先写）
		PartyWindow window = new PartyWindow();
		window.setPartyId(party.getId());
		window.setStallId(stallId);
		window.setAddedByUserId(owner.getId());
		window.setAddedAt(now);
		windowMapper.insert(window);

		// 发起人参与记录：初始游标 0、参与轮次 1
		UserPartyRecord record = new UserPartyRecord();
		record.setUserId(owner.getId());
		record.setPartyId(party.getId());
		record.setSelectedStallId(stallId);
		record.setJoinedAt(now);
		record.setChatJoinSeq(0L);
		record.setLastReadSeq(0L);
		record.setMembershipVersion(1L);
		record.setReminderConfigVersion(0L);
		recordMapper.insert(record);

		// 约定集合点（每局唯一 agreed_marker=1；外键要求发起人参与记录先存在）
		PartyLocation location = locationService.toEntity(agreedPoint, party.getId(), canteenId, owner.getId(), true);
		locationMapper.insert(location);

		return buildDetail(owner.getId(), party);
	}

	/** 分配集合牌编号：000-999 中取该食堂当前未占用的最小号；耗尽返回 409。 */
	private String allocateSignNo(Long canteenId) {
		// 当前读：并发发布时避免旧快照算出重复牌号（唯一键会兜底但会 500）
		Set<String> used = new HashSet<>(partyMapper.listActiveSignNosForUpdate(canteenId));
		for (int i = 0; i < 1000; i++) {
			String candidate = String.format("%03d", i);
			if (!used.contains(candidate)) {
				return candidate;
			}
		}
		throw BizException.conflict(MeetingCodes.SIGN_BOARD_EXHAUSTED, "本食堂集合牌编号已用完，请稍后再试");
	}

	private void checkSchedule(Long userId, LocalDateTime at) {
        if (recordMapper.overlaps(userId, at.minusMinutes(END_AFTER_MINUTES), at.plusMinutes(END_AFTER_MINUTES)) > 0)
            throw BizException.conflict("PARTY_TIME_CONFLICT", "已有饭局与该时段重叠，两场饭局开始时间需至少间隔75分钟");
    }

    // ==================== 查询 ====================

	/** 浏览 / 筛选饭局（分页，按生命周期排序）。 */
	public PageData<PartyOverview> listParties(String pageRaw, String pageSizeRaw, String timeFilter,
			String canteenIdRaw, String onlyRecruitingRaw, String sort) {
		Pages.Page p = Pages.parse(pageRaw, pageSizeRaw, 20);
		LocalDateTime now = Dates.now();

		LambdaQueryWrapper<Party> wrapper = new LambdaQueryWrapper<>();
		if (canteenIdRaw != null && !canteenIdRaw.isBlank()) {
			wrapper.eq(Party::getCanteenId, Ids.parseBody(canteenIdRaw, "canteenId"));
		}
		boolean onlyRecruiting = parseBoolean(onlyRecruitingRaw, "onlyRecruiting", false);
		boolean period = "lunch".equals(timeFilter) || "dinner".equals(timeFilter);
        if (!period && timeFilter != null && !timeFilter.isBlank()) {
			LocalDateTime[] range = timeRange(timeFilter.trim(), now);
			wrapper.ge(Party::getMealTime, range[0]).lt(Party::getMealTime, range[1]);
		}
		List<Party> all = partyMapper.selectList(wrapper);
		if (period) {
            all = all.stream().filter(m -> (m.getMealTime().getHour() < 15) == "lunch".equals(timeFilter)).toList();
        }
        if (onlyRecruiting) {
			all = all.stream().filter(party -> {
				String s = PartyLifecycle.status(party, now);
				return "RECRUITING".equals(s);
			}).toList();
		}
		List<Party> sorted = new ArrayList<>(all);
		Comparator<Party> order = switch (sort) {
            case "soon" -> Comparator.comparing(Party::getMealTime);
            case "newest" -> Comparator.comparing(Party::getCreatedAt).reversed();
            case "seats" -> {
                var seats = new java.util.HashMap<Long,Integer>();
                for (Party m : sorted) seats.put(m.getId(), "RECRUITING".equals(PartyLifecycle.status(m, now))
                    ? m.getMaxCount() - recordMapper.countActive(m.getId()) : -1);
                yield Comparator.<Party>comparingInt(m -> seats.get(m.getId())).reversed().thenComparing(Party::getMealTime);
            }
            case "lifecycle" -> lifecycleComparator(now);
            default -> throw BizException.fieldError("sort","INVALID_FORMAT","不支持的排序");
        };
        sorted.sort(order.thenComparing(Party::getId, Comparator.reverseOrder()));
		long total = sorted.size();
		int from = Math.min(p.offset(), sorted.size());
		int to = Math.min(from + p.pageSize(), sorted.size());
		List<PartyOverview> pageList = sorted.subList(from, to).stream()
				.map(party -> overview(party, now)).toList();
		return PageData.of(p.page(), p.pageSize(), total, pageList);
	}

	/** 饭局详情（非成员看不到集合牌；成员额外看到进度与未读）。 */
	public PartyDetailView detail(Long userId, Long partyId) {
		return buildDetail(userId, requireParty(partyId));
	}

	/** 我发起的饭局。 */
	public PageData<MyCreatedItem> myCreated(Long userId, String pageRaw, String pageSizeRaw) {
		Pages.Page p = Pages.parse(pageRaw, pageSizeRaw, 10);
		LocalDateTime now = Dates.now();
		List<Party> parties = partyMapper.selectList(new LambdaQueryWrapper<Party>()
				.eq(Party::getOwnerId, userId)
				.orderByDesc(Party::getCreatedAt)
				.orderByDesc(Party::getId));
		long total = parties.size();
		int from = Math.min(p.offset(), parties.size());
		int to = Math.min(from + p.pageSize(), parties.size());
		List<MyCreatedItem> list = parties.subList(from, to).stream().map(party -> {
			PartyOverview o = overview(party, now);
			String status = o.status();
			boolean canCancel = !"CANCELLED".equals(status) && !"FINISHED".equals(status);
			return new MyCreatedItem(o.partyId(), o.title(), o.status(), o.mealTime(), o.canteenId(), o.canteenName(),
					o.locationLabel(), o.memberCount(), o.capacity(), o.owner(), canCancel);
		}).toList();
		return PageData.of(p.page(), p.pageSize(), total, list);
	}

	/** 我加入的饭局（默认含参加历史）。 */
	public PageData<MyJoinedItem> myJoined(Long userId, String pageRaw, String pageSizeRaw, String includeHistoryRaw) {
		Pages.Page p = Pages.parse(pageRaw, pageSizeRaw, 10);
		boolean includeHistory = parseBoolean(includeHistoryRaw, "includeHistory", true);
		LocalDateTime now = Dates.now();
		List<UserPartyRecord> records = recordMapper.selectList(new LambdaQueryWrapper<UserPartyRecord>()
				.eq(UserPartyRecord::getUserId, userId)
				.orderByDesc(UserPartyRecord::getJoinedAt)
				.orderByDesc(UserPartyRecord::getId));
		List<MyJoinedItem> items = new ArrayList<>();
		for (UserPartyRecord record : records) {
			if (!includeHistory && record.getLeftAt() != null) {
				continue;
			}
			Party party = partyMapper.selectById(record.getPartyId());
			if (party == null) {
				continue;
			}
			PartyOverview o = overview(party, now);
			if (!includeHistory && ("CANCELLED".equals(o.status()) || "FINISHED".equals(o.status()))) {
				continue;
			}
			items.add(new MyJoinedItem(o.partyId(), o.title(), o.status(), o.mealTime(), o.canteenId(), o.canteenName(),
					o.locationLabel(), o.memberCount(), o.capacity(), o.owner(), Dates.format(record.getLeftAt())));
		}
		long total = items.size();
		int from = Math.min(p.offset(), items.size());
		int to = Math.min(from + p.pageSize(), items.size());
		return PageData.of(p.page(), p.pageSize(), total, new ArrayList<>(items.subList(from, to)));
	}

	// ==================== 参与 ====================

	/**
	 * 加入饭局。
	 * 锁饭局行防止超员；重入会递增参与轮次、把两个游标重置为本局末序号、清空出发到达与旧提醒。
	 */
	@Transactional(rollbackFor = Exception.class)
	public JoinResult join(Long userId, Long partyId, JoinRequest request) {
		userMapper.selectForUpdate(userId);
        User user = permissionService.requireEligible(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		requireBeforeStart(party, now);
		UserPartyRecord existing = recordMapper.selectForUpdate(userId, partyId);
		if (existing != null && existing.getLeftAt() == null) {
			throw BizException.conflict(ErrorCode.ALREADY_JOINED, "你已经在这个饭局里了");
		}
		checkSchedule(userId, party.getMealTime());
        // 当前读：拿到饭局行锁后，普通 COUNT 在 REPEATABLE-READ 下仍是旧快照，会并发超员
		int count = recordMapper.listActiveForUpdate(partyId).size();
		if (count >= party.getMaxCount()) {
			throw BizException.conflict(ErrorCode.PARTY_FULL, "报名人数已满");
		}
		Long selectedStallId = null;
		if (request != null && request.stallId() != null && !request.stallId().isBlank()) {
			selectedStallId = Ids.parseBody(request.stallId(), "stallId");
			if (windowMapper.selectOneForUpdate(partyId, selectedStallId) == null) {
				throw BizException.fieldError("stallId", "INVALID_FORMAT", "请先选择本局候选窗口中的窗口");
			}
		}
		long seq = party.getChatLastSeq() == null ? 0L : party.getChatLastSeq();
		long membershipVersion;
		if (existing != null) {
			membershipVersion = (existing.getMembershipVersion() == null ? 0L : existing.getMembershipVersion()) + 1;
			recordMapper.rejoin(existing.getId(), selectedStallId, now, seq, seq);
		} else {
			UserPartyRecord record = new UserPartyRecord();
			record.setUserId(userId);
			record.setPartyId(partyId);
			record.setSelectedStallId(selectedStallId);
			record.setJoinedAt(now);
			record.setChatJoinSeq(seq);
			record.setLastReadSeq(seq);
			record.setMembershipVersion(1L);
			record.setReminderConfigVersion(0L);
			recordMapper.insert(record);
			membershipVersion = 1L;
		}
		int newCount = count + 1;
		boolean full = newCount >= party.getMaxCount();
		if (full) {
			partyMapper.markFull(partyId);
		}
		notificationService.notify(
				party.getOwnerId(), userId, partyId, null, "MEMBER_JOINED",
				"join:" + partyId + ":" + userId + ":" + membershipVersion,
				"有新成员加入",
				(user.getNickname() == null ? "新成员" : user.getNickname()) + " 加入了饭局「" + party.getTitle() + "」",
				now);
		return new JoinResult(String.valueOf(partyId), full ? "FULL" : "RECRUITING", newCount, party.getMaxCount(),
				Dates.format(now), "MEMBER", membershipVersion, seq, seq);
	}

	/**
	 * 退出饭局。发起人不能退出（只能取消）；开饭前 1 小时内退出记为 LATE。
	 */
	@Transactional(rollbackFor = Exception.class)
	public ExitResult exit(Long userId, Long partyId) {
		permissionService.requireActiveAccount(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		requireBeforeStart(party, now);
		UserPartyRecord record = recordMapper.selectForUpdate(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		if (userId.equals(party.getOwnerId())) {
			throw BizException.conflict(ErrorCode.OWNER_CANNOT_QUIT, "发起人不能退出，请取消饭局");
		}
		String kind = now.isBefore(party.getMealTime().minusHours(1)) ? "EARLY" : "LATE";
		recordMapper.markExit(record.getId(), now, kind);
		int newCount = recordMapper.listActiveForUpdate(partyId).size();
		if (newCount < party.getMaxCount() && Integer.valueOf(PartyLifecycle.FULL).equals(party.getStatus())) {
			partyMapper.markRecruiting(partyId);
			party.setStatus(PartyLifecycle.RECRUITING);
		}
		User user = userMapper.selectById(userId);
		long version = record.getMembershipVersion() == null ? 1L : record.getMembershipVersion();
		notificationService.notify(
				party.getOwnerId(), userId, partyId, null, "MEMBER_LEFT",
				"exit:" + partyId + ":" + userId + ":" + version + ":" + Dates.format(now),
				"有成员退出",
				(user == null || user.getNickname() == null ? "成员" : user.getNickname()) + " 退出了饭局「" + party.getTitle() + "」",
				now);
		String status = PartyLifecycle.status(party, now);
		return new ExitResult(String.valueOf(partyId), status, newCount, "LATE".equals(kind), 0, false,
				Dates.format(now), kind);
	}

	/** 取消饭局：只有发起人可操作；立即释放集合牌编号，保留成员与历史。 */
	@Transactional(rollbackFor = Exception.class)
	public CancelResult cancel(Long userId, Long partyId) {
		permissionService.requireActiveAccount(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		if (party.getOwnerId() == null || !party.getOwnerId().equals(userId)) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.PERMISSION_DENIED, "只有发起人可以取消饭局");
		}
		String status = PartyLifecycle.status(party, now);
		if ("CANCELLED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已经取消");
		}
		if ("FINISHED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已经结束");
		}
		List<UserPartyRecord> activeMembers = recordMapper.listActiveForUpdate(partyId);
		int memberCount = activeMembers.size();
		int updated = partyMapper.markCancelled(partyId, now);
		if (updated == 0) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局状态已变化，请刷新后重试");
		}
		User owner = userMapper.selectById(userId);
		String ownerName = owner == null || owner.getNickname() == null ? "发起人" : owner.getNickname();
		for (UserPartyRecord record : activeMembers) {
			if (record.getUserId().equals(userId)) {
				continue;
			}
			notificationService.notify(record.getUserId(), userId, partyId, null, "PARTY_CANCELLED",
					"cancel:" + partyId + ":" + record.getUserId(),
					"「" + party.getTitle() + "」已取消", ownerName + "取消了这场饭局", now);
		}
		return new CancelResult(String.valueOf(partyId), "CANCELLED", memberCount);
	}

	// ==================== 候选窗口 ====================

	/** 查看饭局候选窗口。 */
	public List<WindowView> windows(Long partyId) {
		requireParty(partyId);
		return windowViews(partyId);
	}

	/** 添加候选窗口：开饭前、有效用户；满员后只有本局成员能继续调整。 */
	@Transactional(rollbackFor = Exception.class)
	public WindowView addWindow(Long userId, Long partyId, WindowAddRequest request) {
		permissionService.requireEligible(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		String status = PartyLifecycle.status(party, now);
		if ("CANCELLED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已取消");
		}
		if ("FINISHED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已结束");
		}
		if ("RUNNING".equals(status)) {
			throw BizException.conflict(MeetingCodes.PARTY_STARTED, "饭局已经开始，不能再调整窗口");
		}
		if ("FULL".equals(status)) {
			UserPartyRecord rec = recordMapper.selectByUserParty(userId, partyId);
			if (rec == null || rec.getLeftAt() != null) {
				throw BizException.conflict(ErrorCode.PARTY_FULL, "饭局已满员，不能再调整窗口");
			}
		}
		Long stallId = Ids.parseBody(request.stallId(), "stallId");
		Stall stall = stallMapper.selectById(stallId);
		if (stall == null || !Integer.valueOf(1).equals(stall.getEnabled()) || !party.getCanteenId().equals(stall.getCanteenId())) {
			throw BizException.fieldError("stallId", "INVALID_FORMAT", "窗口不存在、已停用或不属于本局食堂");
		}
		// 当前读：并发添加同一窗口时，后到的请求能读到先到者已提交的记录，避免主键冲突
		PartyWindow existing = windowMapper.selectOneForUpdate(partyId, stallId);
		if (existing != null) {
			return toWindowView(existing, stall);
		}
		PartyWindow w = new PartyWindow();
		w.setPartyId(partyId);
		w.setStallId(stallId);
		w.setAddedByUserId(userId);
		w.setAddedAt(now);
		windowMapper.insert(w);
		return toWindowView(w, stall);
	}

	/** 成员选择自己计划去的窗口（必须是本局候选窗口）。 */
	@Transactional(rollbackFor = Exception.class)
	public WindowView selectWindow(Long userId, Long partyId, String stallIdRaw) {
		permissionService.requireEligible(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		String status = PartyLifecycle.status(party, now);
		if ("CANCELLED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已取消");
		}
		if ("FINISHED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已结束");
		}
		if ("RUNNING".equals(status)) {
			throw BizException.conflict(MeetingCodes.PARTY_STARTED, "饭局已经开始，不能再更换窗口");
		}
		UserPartyRecord record = recordMapper.selectForUpdate(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		Long stallId = Ids.parseBody(stallIdRaw, "stallId");
		PartyWindow window = windowMapper.selectOneForUpdate(partyId, stallId);
		if (window == null) {
			throw BizException.conflict(MeetingCodes.WINDOW_NOT_IN_PARTY, "该窗口不在本局候选窗口中");
		}
		recordMapper.updateSelectedStall(record.getId(), stallId);
		return toWindowView(window, stallMapper.selectById(stallId));
	}

	// ==================== 内部组装 ====================

	private Party requireParty(Long partyId) {
		Party party = partyMapper.selectById(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		return party;
	}

	private Party lockParty(Long partyId) {
		Party party = partyMapper.selectForUpdate(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		return party;
	}

	/** 参与类操作（加入/退出/调整窗口）必须在开饭前，且饭局未取消/未结束。 */
	private void requireBeforeStart(Party party, LocalDateTime now) {
		String status = PartyLifecycle.status(party, now);
		switch (status) {
			case "CANCELLED" -> throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已取消");
			case "FINISHED" -> throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已结束");
			case "RUNNING" -> throw BizException.conflict(MeetingCodes.PARTY_STARTED, "饭局已经开始，不能再加入或退出");
			default -> { }
		}
	}

	private PartyDetailView buildDetail(Long viewerId, Party party) {
		LocalDateTime now = Dates.now();
		Canteen canteen = canteenMapper.selectById(party.getCanteenId());
		User owner = userMapper.selectById(party.getOwnerId());
		List<MemberView> members = memberViews(party);
		List<WindowView> windows = windowViews(party.getId());
		PartyLocation agreed = locationMapper.selectAgreed(party.getId());
		PointView point = locationService.toView(agreed);
		UserPartyRecord record = viewerId == null ? null : recordMapper.selectByUserParty(viewerId, party.getId());
		boolean isMember = record != null && record.getLeftAt() == null;
		boolean isOwner = party.getOwnerId().equals(viewerId);
		String status = PartyLifecycle.status(party, now);
		boolean terminal = "CANCELLED".equals(status) || "FINISHED".equals(status);
		// 非成员：成员进度（出发/到达/游标）与置顶座位不对外公开，只保留成员基础信息
		if (!isMember) {
			members = members.stream().map(m -> new MemberView(m.userId(), m.nickname(), m.avatarUrl(), m.role(),
					m.selectedStallId(), m.joinedAt(), null, null, null, null, null)).toList();
		}
		SignView sign = (isMember && !terminal && Integer.valueOf(1).equals(party.getSignActive()) && party.getSignNo() != null)
				? new SignView(party.getSignNo(), party.getSignFoodCode(), true) : null;
		PinView pin = isMember ? pinView(party.getId()) : null;
		int memberCount = recordMapper.countActive(party.getId());
		ViewerView viewer;
		if (isMember) {
			long joinSeq = record.getChatJoinSeq() == null ? 0L : record.getChatJoinSeq();
			long readSeq = record.getLastReadSeq() == null ? 0L : record.getLastReadSeq();
			int unread = messageMapper.countUnread(party.getId(), viewerId, Math.max(joinSeq, readSeq));
			viewer = new ViewerView(true, isOwner, record.getMembershipVersion(), record.getChatJoinSeq(),
					record.getLastReadSeq(), unread, Dates.format(record.getDepartedAt()),
					Dates.format(record.getArrivedAt()), record.getReminderMinutes(), record.getReminderConfigVersion());
		} else {
			viewer = new ViewerView(false, isOwner, null, null, null, null, null, null, null, null);
		}
		return new PartyDetailView(
				String.valueOf(party.getId()),
				party.getTitle(),
				status,
				Dates.format(party.getMealTime()),
				String.valueOf(party.getCanteenId()),
				canteen == null ? null : canteen.getName(),
				party.getRemark() == null ? "" : party.getRemark(),
				party.getMaxCount(),
				memberCount,
				Dates.format(party.getCancelledAt()),
				Dates.format(PartyLifecycle.finishedAt(party, now)),
				owner == null ? null : new OwnerView(String.valueOf(owner.getId()), owner.getNickname(), owner.getAvatar()),
				members,
				windows,
				point,
				sign,
				pin,
				viewer,
				party.getChatLastSeq());
	}

	private List<MemberView> memberViews(Party party) {
		List<MemberView> list = new ArrayList<>();
		for (UserPartyRecord record : recordMapper.listActive(party.getId())) {
			User user = userMapper.selectById(record.getUserId());
			list.add(new MemberView(
					String.valueOf(record.getUserId()),
					user == null || user.getNickname() == null ? "" : user.getNickname(),
					user == null || user.getAvatar() == null ? "" : user.getAvatar(),
					record.getUserId().equals(party.getOwnerId()) ? "OWNER" : "MEMBER",
					record.getSelectedStallId() == null ? null : String.valueOf(record.getSelectedStallId()),
					Dates.format(record.getJoinedAt()),
					Dates.format(record.getDepartedAt()),
					Dates.format(record.getArrivedAt()),
					record.getMembershipVersion(),
					record.getChatJoinSeq(),
					record.getLastReadSeq()));
		}
		return list;
	}

	private List<WindowView> windowViews(Long partyId) {
		List<WindowView> list = new ArrayList<>();
		for (PartyWindow window : windowMapper.listByParty(partyId)) {
			list.add(toWindowView(window, stallMapper.selectById(window.getStallId())));
		}
		return list;
	}

	private WindowView toWindowView(PartyWindow window, Stall stall) {
		if (window == null) {
			return null;
		}
		return new WindowView(
				String.valueOf(window.getStallId()),
				stall == null ? null : stall.getName(),
				stall == null ? null : stall.getFloorLabel(),
				window.getAddedByUserId() == null ? null : String.valueOf(window.getAddedByUserId()),
				Dates.format(window.getAddedAt()));
	}

	private PinView pinView(Long partyId) {
		PartySeatPin pin = seatPinMapper.selectByParty(partyId);
		if (pin == null) {
			return null;
		}
		PartyLocation loc = locationMapper.selectById(pin.getLocationId());
		PartyMessage msg = messageMapper.selectByLocation(partyId, pin.getLocationId());
		User author = loc == null ? null : userMapper.selectById(loc.getAuthorId());
		return new PinView(
				msg == null ? null : String.valueOf(msg.getSeq()),
				String.valueOf(pin.getLocationId()),
				loc == null ? null : String.valueOf(loc.getAuthorId()),
				author == null ? null : author.getNickname(),
				String.valueOf(pin.getPinnedBy()),
				Dates.format(pin.getPinnedAt()),
				locationService.toView(loc));
	}

	private PartyOverview overview(Party party, LocalDateTime now) {
		Canteen canteen = canteenMapper.selectById(party.getCanteenId());
		User owner = userMapper.selectById(party.getOwnerId());
		PartyLocation agreed = locationMapper.selectAgreed(party.getId());
		String locationLabel = agreed != null ? locationService.label(agreed) : party.getGatheringPoint();
		return new PartyOverview(
				String.valueOf(party.getId()),
				party.getTitle(),
				PartyLifecycle.status(party, now),
				Dates.format(party.getMealTime()),
				String.valueOf(party.getCanteenId()),
				canteen == null ? null : canteen.getName(),
				locationLabel,
				recordMapper.countActive(party.getId()),
				party.getMaxCount(),
				owner == null ? null : new OwnerView(String.valueOf(owner.getId()), owner.getNickname(), owner.getAvatar()));
	}

	/** 排序：进行中的饭局（报名中/满员/进行中）按开饭时间升序在前，终态按开饭时间降序在后。 */
	private Comparator<Party> lifecycleComparator(LocalDateTime now) {
		return (a, b) -> {
			String sa = PartyLifecycle.status(a, now);
			String sb = PartyLifecycle.status(b, now);
			boolean ta = "CANCELLED".equals(sa) || "FINISHED".equals(sa);
			boolean tb = "CANCELLED".equals(sb) || "FINISHED".equals(sb);
			if (ta != tb) {
				return ta ? 1 : -1;
			}
			int cmp = a.getMealTime().compareTo(b.getMealTime());
			if (ta) {
				cmp = -cmp;
			}
			if (cmp != 0) {
				return cmp;
			}
			return ta ? Long.compare(b.getId(), a.getId()) : Long.compare(a.getId(), b.getId());
		};
	}

	private LocalDateTime[] timeRange(String timeFilter, LocalDateTime now) {
		LocalDateTime today = now.toLocalDate().atStartOfDay();
		return switch (timeFilter) {
			case "TODAY_LUNCH" -> new LocalDateTime[] { today.plusHours(11), today.plusHours(14) };
			case "TODAY_DINNER" -> new LocalDateTime[] { today.plusHours(17), today.plusHours(20) };
			case "TOMORROW" -> new LocalDateTime[] { today.plusDays(1), today.plusDays(2) };
			default -> throw BizException.fieldError("timeFilter", "INVALID_ENUM", "timeFilter 只能是 lunch / dinner / TODAY_LUNCH / TODAY_DINNER / TOMORROW");
		};
	}

	private boolean parseBoolean(String raw, String field, boolean fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		if ("true".equalsIgnoreCase(raw.trim())) {
			return true;
		}
		if ("false".equalsIgnoreCase(raw.trim())) {
			return false;
		}
		throw BizException.fieldError(field, "INVALID_FORMAT", field + " 只能是 true 或 false");
	}

	private String requireText(String raw, String field, int maxCodePoints, String label) {
		String value = raw == null ? "" : raw.trim();
		int length = value.codePointCount(0, value.length());
		if (length < 1 || length > maxCodePoints) {
			throw BizException.fieldError(field, "OUT_OF_RANGE", label + "需为 1～" + maxCodePoints + " 字");
		}
		return value;
	}

	/** 供其他 service 复用：解析路径上的 partyId。 */
	public static Long parsePartyId(String raw) {
		return Ids.parsePath(raw, ErrorCode.PARTY_NOT_FOUND, "饭局ID格式非法或不存在");
	}
}
