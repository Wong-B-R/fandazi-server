package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.PartyDtos.PinRemovedView;
import com.szu.fandazi.dto.PartyDtos.PinView;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.PartyLocation;
import com.szu.fandazi.entity.PartyMessage;
import com.szu.fandazi.entity.PartySeatPin;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.mapper.PartyLocationMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.PartyMessageMapper;
import com.szu.fandazi.mapper.PartySeatPinMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.Ids;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 发起人置顶座位：
 * - 只有本局发起人能操作；
 * - 目标必须是一条同局、当前仍有效的 LOCATION 消息；
 * - 只原子更新 party_seat_pin 指针，不改约定集合点；
 * - 校验失败时不覆盖原座位（事务回滚）。
 */
@Service
@RequiredArgsConstructor
public class SeatPinService {

	private final PartyMapper partyMapper;
	private final PartyLocationMapper locationMapper;
	private final PartyMessageMapper messageMapper;
	private final PartySeatPinMapper seatPinMapper;
	private final UserMapper userMapper;
	private final UserPartyRecordMapper recordMapper;
	private final LocationService locationService;
	private final PermissionService permissionService;

	/** 置顶指定位置消息。 */
	@Transactional(rollbackFor = Exception.class)
	public PinView pin(Long userId, Long partyId, String messageSeqRaw) {
		permissionService.requireUser(userId);
		LocalDateTime now = Dates.now();
		Party party = lockParty(partyId);
		String status = PartyLifecycle.status(party, now);
		if ("CANCELLED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已取消");
		}
		if ("FINISHED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已结束");
		}
		if (!party.getOwnerId().equals(userId)) {
			throw new BizException(HttpStatus.FORBIDDEN, MeetingCodes.NOT_PARTY_OWNER, "仅发起人可以置顶座位");
		}
		UserPartyRecord record = recordMapper.selectByUserParty(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		long seq = Ids.parseBody(messageSeqRaw, "messageSeq");
		PartyMessage message = messageMapper.selectBySeq(partyId, seq);
		if (message == null) {
			throw new BizException(HttpStatus.NOT_FOUND, MeetingCodes.MESSAGE_NOT_FOUND, "位置消息不存在");
		}
		if (!"LOCATION".equals(message.getMessageKind()) || message.getLocationId() == null) {
			throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.SEAT_PIN_TARGET_INVALID, "只能置顶位置消息");
		}
		if (message.getSeq() <= (record.getChatJoinSeq() == null ? 0L : record.getChatJoinSeq())) {
			throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.SEAT_PIN_TARGET_INVALID, "该位置消息不在可见范围内");
		}
		PartyLocation location = locationMapper.selectById(message.getLocationId());
		if (location == null) {
			throw new BizException(HttpStatus.CONFLICT, MeetingCodes.SEAT_PIN_TARGET_INVALID, "该位置不可用");
		}
		PartySeatPin pin = new PartySeatPin();
		pin.setPartyId(partyId);
		pin.setLocationId(location.getId());
		pin.setPinnedBy(userId);
		pin.setPinnedAt(now);
		// 当前读：拿到饭局锁后用 FOR UPDATE 看最新置顶，避免并发首次置顶重复 INSERT 报主键冲突
		PartySeatPin existing = seatPinMapper.selectByPartyForUpdate(partyId);
		if (existing == null) {
			seatPinMapper.insert(pin);
		} else {
			seatPinMapper.update(pin);
		}
		User author = userMapper.selectById(location.getAuthorId());
		return new PinView(
				String.valueOf(message.getSeq()),
				String.valueOf(location.getId()),
				String.valueOf(location.getAuthorId()),
				author == null ? null : author.getNickname(),
				String.valueOf(userId),
				Dates.format(now),
				locationService.toView(location));
	}

	/** 取消置顶（仅发起人）。 */
	@Transactional(rollbackFor = Exception.class)
	public PinRemovedView unpin(Long userId, Long partyId) {
		permissionService.requireUser(userId);
		Party party = lockParty(partyId);
		if (!party.getOwnerId().equals(userId)) {
			throw new BizException(HttpStatus.FORBIDDEN, MeetingCodes.NOT_PARTY_OWNER, "仅发起人可以取消置顶");
		}
		int removed = seatPinMapper.deleteByParty(partyId);
		return new PinRemovedView(String.valueOf(partyId), removed > 0);
	}

	private Party lockParty(Long partyId) {
		Party party = partyMapper.selectForUpdate(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		return party;
	}
}
