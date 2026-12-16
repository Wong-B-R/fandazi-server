package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.ChatDtos.ChatSessionItem;
import com.szu.fandazi.dto.ChatDtos.MessagePage;
import com.szu.fandazi.dto.ChatDtos.MessageView;
import com.szu.fandazi.dto.ChatDtos.ReadStateRequest;
import com.szu.fandazi.dto.ChatDtos.ReadStateView;
import com.szu.fandazi.dto.ChatDtos.SendMessageRequest;
import com.szu.fandazi.dto.ChatDtos.SendReceipt;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.dto.PartyDtos.PointView;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.PartyLocation;
import com.szu.fandazi.entity.PartyMessage;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.mapper.PartyLocationMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.PartyMessageMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.Ids;
import com.szu.fandazi.util.Pages;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 快捷群聊（集合助手版，单库 MySQL）：
 * - 发送：锁 party 行后做幂等校验（clientMsgId + 内容摘要）→ 分配 chat_last_seq → 落库；
 * - 去重：同号同摘要返回原回执（200），同号异参返回 409；
 * - 游标：读取范围 seq > chat_join_seq；已读游标只增不减、不超过 chat_last_seq；
 * - 未读：本人已读游标之后、非本人发送的消息条数；
 * - 出发/到达：直接到达允许，到达后不能再退回出发，同轮重复报到不新增消息。
 */
@Service
@RequiredArgsConstructor
public class MessageService {

	private static final Set<String> KINDS = Set.of("QUICK", "LATE", "LOCATION", "DEPART", "ARRIVE");
	private static final Set<Integer> LATE_MINUTES = Set.of(3, 5, 10, 15, 20, 30);

	private final PartyMapper partyMapper;
	private final UserPartyRecordMapper recordMapper;
	private final PartyMessageMapper messageMapper;
	private final PartyLocationMapper locationMapper;
	private final UserMapper userMapper;
	private final LocationService locationService;

	/** 发送结果：receipt + 是否新建（false 表示幂等命中原消息）。 */
	public record SendOutcome(SendReceipt receipt, boolean created) {
	}

	// ==================== 发送消息 ====================

	/**
	 * 发送一条群聊消息事务。
	 */
	@Transactional(rollbackFor = Exception.class)
	public SendOutcome send(Long userId, Long partyId, SendMessageRequest request) {
		LocalDateTime now = Dates.now();
		String rawKind = request.messageKind() == null ? "" : request.messageKind().trim().toUpperCase();
		if (!KINDS.contains(rawKind)) {
			throw BizException.fieldError("messageKind", "INVALID_ENUM", "messageKind 只能是 QUICK/LATE/LOCATION/DEPART/ARRIVE");
		}

		// 先做与库无关的字段校验，并归一到最终消息类型
		String kind = rawKind;
		String phraseCode = null;
		Integer phraseVersion = 1;
		Integer lateMinutes = null;
		LocationService.ResolvedPoint resolvedLocation = null;

		if ("QUICK".equals(kind)) {
			phraseCode = request.phraseCode() == null ? "" : request.phraseCode().trim();
			phraseVersion = request.phraseVersion() == null ? PhraseCatalog.CURRENT_VERSION : request.phraseVersion();
			if (request.lateMinutes() != null || request.location() != null) {
				throw BizException.fieldError("messageKind", "INVALID_FORMAT", "QUICK 消息只允许填写 phraseCode / phraseVersion");
			}
			if (phraseVersion != PhraseCatalog.CURRENT_VERSION) {
				throw BizException.fieldError("phraseVersion", "INVALID_ENUM", "当前只支持短句词库版本 1");
			}
			if (!PhraseCatalog.exists(phraseCode)) {
				throw BizException.fieldError("phraseCode", "INVALID_ENUM", "不支持的快捷短句编码");
			}
			if ("G0_0".equals(phraseCode)) {
				// 「我出发了」归一为 DEPART，与前端演示行为一致（会同步更新出发时间）
				kind = "DEPART";
				phraseCode = null;
				phraseVersion = 1;
			} else if ("G0_1".equals(phraseCode)) {
				kind = "ARRIVE";
				phraseCode = null;
				phraseVersion = 1;
			} else if ("G1_5".equals(phraseCode)) {
				throw BizException.fieldError("phraseCode", "INVALID_ENUM", "「我可能会迟到」请使用 LATE 类型并填写 lateMinutes");
			}
		} else if ("LATE".equals(kind)) {
			lateMinutes = request.lateMinutes();
			if (lateMinutes == null || !LATE_MINUTES.contains(lateMinutes)) {
				throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.LATE_MINUTES_INVALID, "迟到分钟只能是 3、5、10、15、20、30");
			}
			if (request.phraseCode() != null || request.location() != null) {
				throw BizException.fieldError("messageKind", "INVALID_FORMAT", "LATE 消息只允许填写 lateMinutes");
			}
		} else if ("LOCATION".equals(kind)) {
			if (request.phraseCode() != null || request.lateMinutes() != null) {
				throw BizException.fieldError("messageKind", "INVALID_FORMAT", "LOCATION 消息只允许填写 location");
			}
			if (request.location() == null) {
				throw BizException.fieldError("location", "REQUIRED", "location 不能为空");
			}
		} else {
			// DEPART / ARRIVE：不附加任何参数
			if (request.phraseCode() != null || request.phraseVersion() != null || request.lateMinutes() != null || request.location() != null) {
				throw BizException.fieldError("messageKind", "INVALID_FORMAT", kind + " 消息不能附加其他参数");
			}
		}

		// 锁饭局行 + 锁本人参与记录行
		Party party = partyMapper.selectForUpdate(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		UserPartyRecord record = recordMapper.selectForUpdate(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		String mode = PartyLifecycle.chatMode(party, now);
		if ("CLOSED".equals(mode)) {
			throw new BizException(HttpStatus.GONE, MeetingCodes.CHAT_CLOSED, "本场饭局已关闭互动");
		}
		if ("READ_ONLY".equals(mode)) {
			throw BizException.conflict(MeetingCodes.CHAT_READ_ONLY, "本场饭局已结束，群聊只读");
		}
		if ("LOCATION".equals(kind)) {
			resolvedLocation = locationService.resolve(party.getCanteenId(),
					request.location().floorLabel(), request.location().anchorKind(), request.location().anchorId(),
					request.location().directionCode(), request.location().distanceCode(), request.location().tags(), "location");
		}

		// 幂等：同一参与轮次 + 同一客户端消息号
		long membershipVersion = record.getMembershipVersion() == null ? 1L : record.getMembershipVersion();
		byte[] clientMsgIdBytes = request.clientMsgId().getBytes(StandardCharsets.UTF_8);
		byte[] payloadHash = payloadHash(kind, phraseCode, phraseVersion, lateMinutes, resolvedLocation);
		PartyMessage existing = messageMapper.selectByClientMsgId(partyId, userId, membershipVersion, clientMsgIdBytes);
		if (existing != null) {
			if (!Arrays.equals(existing.getPayloadHash(), payloadHash)) {
				throw BizException.conflict(MeetingCodes.MESSAGE_ID_CONFLICT, "clientMsgId 已用于内容不同的请求");
			}
			return new SendOutcome(receipt(existing), false);
		}

		// 报到类消息的状态机
		if ("DEPART".equals(kind) || "ARRIVE".equals(kind)) {
			if ("DEPART".equals(kind) && record.getArrivedAt() != null) {
				throw BizException.conflict(MeetingCodes.CHECKIN_STATE_CONFLICT, "你已经到达，不能再退回出发");
			}
			boolean repeated = "DEPART".equals(kind)
					? record.getDepartedAt() != null : record.getArrivedAt() != null;
			if (repeated) {
				PartyMessage previous = messageMapper.selectLatestByKind(partyId, userId, membershipVersion, kind);
				if (previous != null) {
					return new SendOutcome(receipt(previous), false);
				}
			}
			if ("DEPART".equals(kind)) {
				recordMapper.setDeparted(record.getId(), now);
			} else {
				recordMapper.setArrived(record.getId(), now);
			}
		}

		// LOCATION：先写位置快照，再写引用它的消息
		Long locationId = null;
		if ("LOCATION".equals(kind)) {
			PartyLocation loc = locationService.toEntity(resolvedLocation, partyId, party.getCanteenId(), userId, false);
			locationMapper.insert(loc);
			locationId = loc.getId();
		}

		long seq = (party.getChatLastSeq() == null ? 0L : party.getChatLastSeq()) + 1;
		PartyMessage message = new PartyMessage();
		message.setPartyId(partyId);
		message.setSeq(seq);
		message.setSenderId(userId);
		message.setMembershipVersion(membershipVersion);
		message.setClientMsgId(clientMsgIdBytes);
		message.setPayloadHash(payloadHash);
		message.setMessageKind(kind);
		message.setPhraseCode(phraseCode);
		message.setPhraseVersion(phraseVersion == null ? 1 : phraseVersion);
		message.setLateMinutes(lateMinutes);
		message.setLocationId(locationId);
		message.setSentAt(now);
		partyMapper.updateChatLastSeq(partyId, seq);
		messageMapper.insert(message);
		return new SendOutcome(receipt(message), true);
	}

	// ==================== 消息列表 ====================

	/**
	 * 读取本局消息页。
	 * - 不传游标：取最近一页；
	 * - afterSeq：只取更新消息（升序）；
	 * - beforeSeq：只取更早消息（取最近的一页，升序返回）；
	 * - 统一只返回 seq > chat_join_seq 的消息。
	 */
	public MessagePage list(Long userId, Long partyId, String beforeRaw, String afterRaw, String limitRaw) {
		LocalDateTime now = Dates.now();
		Party party = partyMapper.selectById(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		UserPartyRecord record = recordMapper.selectByUserParty(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		String mode = PartyLifecycle.chatMode(party, now);
		if ("CLOSED".equals(mode)) {
			throw new BizException(HttpStatus.GONE, MeetingCodes.CHAT_CLOSED, "本场饭局已关闭互动");
		}
		boolean hasBefore = beforeRaw != null && !beforeRaw.isBlank();
		boolean hasAfter = afterRaw != null && !afterRaw.isBlank();
		if (hasBefore && hasAfter) {
			throw BizException.fieldError("beforeSeq", "INVALID_FORMAT", "beforeSeq 与 afterSeq 互斥，只能传一个");
		}
		Long beforeSeq = hasBefore ? parseSeq(beforeRaw, "beforeSeq", false) : null;
		Long afterSeq = hasAfter ? parseSeq(afterRaw, "afterSeq", true) : null;
		int limit = parseLimit(limitRaw);

		long floor = record.getChatJoinSeq() == null ? 0L : record.getChatJoinSeq();
		List<PartyMessage> messages;
		boolean hasMore;
		if (afterSeq != null) {
			long lower = Math.max(floor, afterSeq);
			List<PartyMessage> fetched = messageMapper.listAfter(partyId, lower, limit + 1);
			hasMore = fetched.size() > limit;
			messages = new ArrayList<>(fetched.subList(0, Math.min(limit, fetched.size())));
		} else {
			long upper = beforeSeq != null ? beforeSeq : Long.MAX_VALUE;
			List<PartyMessage> fetched = messageMapper.listBefore(partyId, upper, floor, limit + 1);
			hasMore = fetched.size() > limit;
			if (fetched.size() > limit) {
				messages = new ArrayList<>(fetched.subList(fetched.size() - limit, fetched.size()));
			} else {
				messages = new ArrayList<>(fetched);
			}
		}
		List<MessageView> views = new ArrayList<>();
		Map<Long, User> users = new HashMap<>();
		for (PartyMessage message : messages) {
			views.add(messageView(message, userId, users));
		}
		String nextBeforeSeq = views.isEmpty() ? null : views.get(0).seq();
		String nextAfterSeq = views.isEmpty() ? null : views.get(views.size() - 1).seq();
		return new MessagePage(String.valueOf(partyId), mode, record.getMembershipVersion(), views, hasMore,
				nextBeforeSeq, nextAfterSeq);
	}

	// ==================== 发送回执 ====================

	/** 按本人 + 饭局 + 客户端消息号查询发送回执（退出后仍可查）。 */
	public SendReceipt receipt(Long userId, Long partyId, String clientMsgId) {
		Party party = partyMapper.selectById(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		PartyMessage message = messageMapper.selectLatestByClientMsgId(partyId, userId,
				clientMsgId.getBytes(StandardCharsets.UTF_8));
		if (message == null) {
			throw new BizException(HttpStatus.NOT_FOUND, MeetingCodes.MESSAGE_NOT_FOUND, "没有找到这条消息的发送回执");
		}
		return receipt(message);
	}

	// ==================== 已读确认 ====================

	/**
	 * 确认已读：游标只能单调前进，最多推进到本局 chat_last_seq；
	 * 参与版本必须与当前记录一致，旧版本不能覆盖新版本。
	 */
	@Transactional(rollbackFor = Exception.class)
	public ReadStateView readState(Long userId, Long partyId, ReadStateRequest request) {
		LocalDateTime now = Dates.now();
		Party party = partyMapper.selectForUpdate(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		UserPartyRecord record = recordMapper.selectForUpdate(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		String mode = PartyLifecycle.chatMode(party, now);
		if ("CLOSED".equals(mode)) {
			throw new BizException(HttpStatus.GONE, MeetingCodes.CHAT_CLOSED, "本场饭局已关闭互动");
		}
		long membershipVersion = parseSeq(request.membershipVersion(), "membershipVersion", false);
		long readSeq = parseSeq(request.readSeq(), "readSeq", true);
		long currentVersion = record.getMembershipVersion() == null ? 1L : record.getMembershipVersion();
		if (membershipVersion != currentVersion) {
			throw BizException.conflict(MeetingCodes.MEMBERSHIP_VERSION_MISMATCH, "参与版本已变化，请刷新后重试");
		}
		long lastSeq = party.getChatLastSeq() == null ? 0L : party.getChatLastSeq();
		long current = record.getLastReadSeq() == null ? 0L : record.getLastReadSeq();
		long target = Math.max(current, Math.min(readSeq, lastSeq));
		if (target > current) {
			recordMapper.updateReadSeq(record.getId(), target);
		}
		int unread = messageMapper.countUnread(partyId, userId, target);
		return new ReadStateView(String.valueOf(partyId), membershipVersion, target, unread, Dates.format(now));
	}

	// ==================== 我的会话（未读） ====================

	/** 我的饭局会话与未读数：只列当前成员且会话未关闭的饭局。 */
	public PageData<ChatSessionItem> sessions(Long userId, String pageRaw, String pageSizeRaw) {
		Pages.Page p = Pages.parse(pageRaw, pageSizeRaw, 20);
		LocalDateTime now = Dates.now();
		List<ChatSessionItem> items = new ArrayList<>();
		for (UserPartyRecord record : recordMapper.listActiveByUser(userId)) {
			Party party = partyMapper.selectById(record.getPartyId());
			if (party == null) {
				continue;
			}
			String mode = PartyLifecycle.chatMode(party, now);
			if ("CLOSED".equals(mode)) {
				continue;
			}
			long joinSeq = record.getChatJoinSeq() == null ? 0L : record.getChatJoinSeq();
			long readSeq = record.getLastReadSeq() == null ? 0L : record.getLastReadSeq();
			int unread = messageMapper.countUnread(party.getId(), userId, Math.max(joinSeq, readSeq));
			PartyMessage latest = messageMapper.selectLatestAfter(party.getId(), joinSeq);
			String preview = null;
			if (latest != null) {
				preview = content(latest, latest.getLocationId() == null ? null
						: locationMapper.selectById(latest.getLocationId()));
				if (preview != null && preview.codePointCount(0, preview.length()) > 120) {
					preview = preview.substring(0, preview.offsetByCodePoints(0, 120));
				}
			}
			items.add(new ChatSessionItem(
					String.valueOf(party.getId()),
					party.getTitle(),
					PartyLifecycle.status(party, now),
					mode,
					unread,
					latest == null ? null : Dates.format(latest.getSentAt()),
					preview,
					Dates.format(PartyLifecycle.chatClosesAt(party, now)),
					record.getMembershipVersion(),
					record.getChatJoinSeq(),
					record.getLastReadSeq()));
		}
		items.sort((a, b) -> {
			if (a.lastMessageAt() == null && b.lastMessageAt() == null) {
				return b.partyId().compareTo(a.partyId());
			}
			if (a.lastMessageAt() == null) {
				return 1;
			}
			if (b.lastMessageAt() == null) {
				return -1;
			}
			int cmp = b.lastMessageAt().compareTo(a.lastMessageAt());
			return cmp != 0 ? cmp : b.partyId().compareTo(a.partyId());
		});
		long total = items.size();
		int from = Math.min(p.offset(), items.size());
		int to = Math.min(from + p.pageSize(), items.size());
		return PageData.of(p.page(), p.pageSize(), total, new ArrayList<>(items.subList(from, to)));
	}

	// ==================== 工具 ====================

	private MessageView messageView(PartyMessage message, Long viewerId, Map<Long, User> users) {
		User sender = users.computeIfAbsent(message.getSenderId(), id -> userMapper.selectById(id));
		PartyLocation loc = message.getLocationId() == null ? null : locationMapper.selectById(message.getLocationId());
		PointView point = locationService.toView(loc);
		boolean own = message.getSenderId().equals(viewerId);
		return new MessageView(
				String.valueOf(message.getSeq()),
				String.valueOf(message.getPartyId()),
				String.valueOf(message.getSenderId()),
				sender == null ? "" : sender.getNickname(),
				sender == null ? "" : sender.getAvatar(),
				message.getMessageKind(),
				message.getPhraseCode(),
				message.getPhraseVersion(),
				message.getLateMinutes(),
				message.getLocationId() == null ? null : String.valueOf(message.getLocationId()),
				point,
				content(message, loc),
				Dates.format(message.getSentAt()),
				own,
				own ? new String(message.getClientMsgId(), StandardCharsets.UTF_8) : null);
	}

	/** 消息的可读文本（由类型/短句编码/位置快照推导，库里不存正文）。 */
	private String content(PartyMessage message, PartyLocation loc) {
		return switch (message.getMessageKind() == null ? "" : message.getMessageKind()) {
			case "QUICK" -> {
				String text = PhraseCatalog.text(message.getPhraseCode());
				yield text == null ? "" : text;
			}
			case "LATE" -> "我可能会迟到 " + (message.getLateMinutes() == null ? "" : message.getLateMinutes()) + " 分钟";
			case "LOCATION" -> loc == null ? "分享了位置" : "分享了位置 · " + locationService.label(loc);
			case "DEPART" -> "我出发了";
			case "ARRIVE" -> "我到了";
			default -> "";
		};
	}

	private SendReceipt receipt(PartyMessage message) {
		String time = Dates.format(message.getSentAt());
		return new SendReceipt(
				String.valueOf(message.getPartyId()),
				new String(message.getClientMsgId(), StandardCharsets.UTF_8),
				String.valueOf(message.getSeq()),
				"WRITTEN",
				time,
				time);
	}

	/** 请求内容摘要（同一语义请求 -> 同一摘要，用于幂等判断“同号异参”）。 */
	private byte[] payloadHash(String kind, String phraseCode, Integer phraseVersion, Integer lateMinutes,
			LocationService.ResolvedPoint location) {
		StringBuilder sb = new StringBuilder();
		sb.append(kind).append('|')
				.append(phraseCode == null ? "" : phraseCode).append('|')
				.append(phraseVersion == null ? "" : phraseVersion).append('|')
				.append(lateMinutes == null ? "" : lateMinutes).append('|');
		if (location != null) {
			sb.append(location.floorLabel()).append('|')
					.append(location.stallId() == null ? "F" + location.facilityId() : "S" + location.stallId()).append('|')
					.append(location.directionCode() == null ? "" : location.directionCode()).append('|')
					.append(location.distanceCode() == null ? "" : location.distanceCode()).append('|')
					.append(String.join(",", location.tags()));
		}
		try {
			return MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private long parseSeq(String raw, String field, boolean allowZero) {
		String value = raw == null ? "" : raw.trim();
		String pattern = allowZero ? "^(0|[1-9][0-9]{0,18})$" : "^[1-9][0-9]{0,18}$";
		if (!value.matches(pattern)) {
			throw BizException.fieldError(field, "INVALID_FORMAT", field + " 格式不正确");
		}
		try {
			return Long.parseLong(value);
		} catch (NumberFormatException overflow) {
			throw BizException.fieldError(field, "INVALID_FORMAT", field + " 超出范围");
		}
	}

	private int parseLimit(String raw) {
		if (raw == null || raw.isBlank()) {
			return 20;
		}
		try {
			int value = Integer.parseInt(raw.trim());
			if (value < 1 || value > 50) {
				throw BizException.fieldError("limit", "OUT_OF_RANGE", "limit 需为 1～50");
			}
			return value;
		} catch (NumberFormatException e) {
			throw BizException.fieldError("limit", "INVALID_FORMAT", "limit 必须是整数");
		}
	}
}
