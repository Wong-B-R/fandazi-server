package com.szu.fandazi.service.impl;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.MyCreatedPartyVO;
import com.szu.fandazi.dto.MyJoinedPartyVO;
import com.szu.fandazi.dto.PartyDetailVO;
import com.szu.fandazi.dto.PartyMemberVO;
import com.szu.fandazi.dto.PartyOwnerVO;
import com.szu.fandazi.dto.PartyQuery;
import com.szu.fandazi.dto.PartySummaryVO;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.CanteenMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.query.PartyMemberIds;
import com.szu.fandazi.query.PartyReadRepository;
import org.springframework.transaction.annotation.Transactional;
import com.szu.fandazi.query.QueryValidator;
import com.szu.fandazi.query.ValidatedQuery;
import com.szu.fandazi.service.PartyQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 第 3 周查询实现：数据库先过滤排序分页，再批量补齐当前页关联信息、当前成员一律看 member_ids */
@Service
@RequiredArgsConstructor
public class PartyQueryServiceImpl implements PartyQueryService {

	private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
	private static final ZoneOffset OFFSET_SHANGHAI = ZoneOffset.ofHours(8);
	private static final DateTimeFormatter OUTPUT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

	private final PartyMapper partyMapper;
	private final PartyReadRepository readRepository;
	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final CanteenMapper canteenMapper;

    @Override
    @Transactional(readOnly=true)
    public PageData<PartySummaryVO> list(PartyQuery query) {
        ValidatedQuery v=QueryValidator.validate(query,20);
        PartyReadRepository.Page page=readRepository.publicPage(v);
        return PageData.of(v.page(),v.pageSize(),page.total(),enrichSummaries(page.rows().stream().map(PartyReadRepository.Row::party).toList()));
    }

	@Override
	public PartyDetailVO detail(String partyId) {
		if (!QueryValidator.isValidId(partyId)) {
			throw notFound();
		}
		Party party = partyMapper.selectById(Long.valueOf(partyId));
		if (party == null) {
			throw notFound();
		}

		PartyDetailVO vo = new PartyDetailVO();
		BeanUtils.copyProperties(enrichSummaries(List.of(party)).get(0), vo);
		vo.setCanteenId(String.valueOf(party.getCanteenId()));
		vo.setPaymentMethod(paymentMethod(party.getPayType()));
		vo.setRemark(party.getRemark() == null ? "" : party.getRemark());

		List<Long> memberIds = PartyMemberIds.parse(party.getMemberIds(), party.getId());
		Map<Long, User> users = loadUsers(memberIds);
		Map<Long, UserProfile> profiles = loadProfiles(memberIds);
		List<PartyMemberVO> members = new ArrayList<>();
		for (Long id : memberIds) {
			PartyMemberVO member = new PartyMemberVO();
			member.setUserId(String.valueOf(id));
			User user = users.get(id);
			member.setNickname(user == null ? "" : user.getNickname());
			member.setRole(Objects.equals(id, party.getOwnerId()) ? "OWNER" : "MEMBER");
			UserProfile profile = profiles.get(id);
			member.setTasteTags(tasteTags(profile));
			members.add(member);
		}
		vo.setMembers(members);
		return vo;
	}

    @Override
    @Transactional(readOnly=true)
    public PageData<MyCreatedPartyVO> created(PartyQuery query,Long userId) {
        ValidatedQuery v=QueryValidator.validate(query,10);
        PartyReadRepository.Page page=readRepository.createdPage(v,userId);
        List<Party> parties=page.rows().stream().map(PartyReadRepository.Row::party).toList();
        OwnerContext context=loadContext(parties);
        User me=userMapper.selectById(userId);
        boolean eligible=me!=null && Integer.valueOf(2).equals(me.getVerifyStatus()) && Integer.valueOf(1).equals(me.getStatus());
        List<MyCreatedPartyVO> result=new ArrayList<>();
        for(Party party:parties) {
            MyCreatedPartyVO vo=new MyCreatedPartyVO();BeanUtils.copyProperties(toSummary(party,context),vo);
            vo.setCanCancel(eligible && isActive(party));result.add(vo);
        }
        return PageData.of(v.page(),v.pageSize(),page.total(),result);
    }

    @Override
    @Transactional(readOnly=true)
    public PageData<MyJoinedPartyVO> joined(PartyQuery query,Long userId) {
        ValidatedQuery v=QueryValidator.validate(query,10);
        PartyReadRepository.Page page=readRepository.joinedPage(v,userId);
        OwnerContext context=loadContext(page.rows().stream().map(PartyReadRepository.Row::party).toList());
        List<MyJoinedPartyVO> result=new ArrayList<>();
        for(PartyReadRepository.Row row:page.rows()) {
            MyJoinedPartyVO vo=new MyJoinedPartyVO();BeanUtils.copyProperties(toSummary(row.party(),context),vo);
            vo.setLeftAt(formatTime(row.leftAt()));result.add(vo);
        }
        return PageData.of(v.page(),v.pageSize(),page.total(),result);
    }

	// ---------------- 内部工具 ----------------

	private record OwnerContext(Map<Long, User> users, Map<Long, UserProfile> profiles, Map<Long, Canteen> canteens) {
	}

	private OwnerContext loadContext(List<Party> parties) {
		List<Long> owners = ownerIds(parties);
		List<Long> canteenIds = parties.stream().map(Party::getCanteenId)
				.filter(Objects::nonNull).distinct().toList();
		Map<Long, Canteen> canteens = new HashMap<>();
		for (Canteen canteen : canteenIds.isEmpty() ? List.<Canteen>of() : canteenMapper.selectBatchIds(canteenIds)) {
			canteens.put(canteen.getId(), canteen);
		}
		return new OwnerContext(loadUsers(owners), loadProfiles(owners), canteens);
	}

	private List<PartySummaryVO> enrichSummaries(List<Party> parties) {
		if (parties.isEmpty()) {
			return List.of();
		}
		OwnerContext context = loadContext(parties);
		List<PartySummaryVO> result = new ArrayList<>();
		for (Party party : parties) {
			result.add(toSummary(party, context));
		}
		return result;
	}

	private PartySummaryVO toSummary(Party party, OwnerContext context) {
		PartySummaryVO vo = new PartySummaryVO();
		vo.setPartyId(String.valueOf(party.getId()));
		vo.setStatus(effectiveStatus(party));
		vo.setMealTime(formatTime(party.getMealTime()));
		Canteen canteen = context.canteens().get(party.getCanteenId());
		vo.setCanteenName(canteen == null ? "" : canteen.getName());
		vo.setStallName(party.getWindowName());
		vo.setMemberCount(party.getCurrentCount());
		vo.setCapacity(party.getMaxCount());
		vo.setOwner(toOwner(party.getOwnerId(), context));
		return vo;
	}

	private PartyOwnerVO toOwner(Long ownerId, OwnerContext context) {
		PartyOwnerVO owner = new PartyOwnerVO();
		owner.setUserId(String.valueOf(ownerId));
		User user = context.users().get(ownerId);
		owner.setNickname(user == null ? "" : user.getNickname());
		owner.setTasteTags(tasteTags(context.profiles().get(ownerId)));
		return owner;
	}

	private List<String> tasteTags(UserProfile profile) {
		return profile == null || profile.getTasteTags() == null ? List.of() : profile.getTasteTags();
	}

	private Map<Long, User> loadUsers(List<Long> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		return userMapper.selectBatchIds(ids).stream()
				.filter(Objects::nonNull)
				.collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
	}

	private Map<Long, UserProfile> loadProfiles(List<Long> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		return userProfileMapper.selectBatchIds(ids).stream()
				.filter(Objects::nonNull)
				.collect(Collectors.toMap(UserProfile::getUserId, Function.identity(), (a, b) -> a));
	}

	private List<Long> ownerIds(List<Party> parties) {
		return parties.stream().map(Party::getOwnerId).filter(Objects::nonNull).distinct().toList();
	}

	/** status=1/2 但已过 mealTime 时即时派生 FINISHED；status=3 永远是 CANCELLED */
	private static String effectiveStatus(Party party) {
		Integer status = party.getStatus();
		if (status == null) {
			return "RECRUITING";
		}
		if (status == 3) {
			return "CANCELLED";
		}
		if (status == 4) {
			return "FINISHED";
		}
		if (party.getMealTime() != null && !party.getMealTime().isAfter(LocalDateTime.now(ZONE_SHANGHAI))) {
			return "FINISHED";
		}
		return status == 2 ? "FULL" : "RECRUITING";
	}

	private static boolean isActive(Party party) {
		return "RECRUITING".equals(effectiveStatus(party)) || "FULL".equals(effectiveStatus(party));
	}

	private static String paymentMethod(Integer payType) {
		if (payType == null) {
			return "";
		}
		return switch (payType) {
			case 1 -> "AA";
			case 2 -> "SEPARATE";
			case 3 -> "OWNER_PAY";
			default -> "";
		};
	}

	private static String formatTime(LocalDateTime time) {
		return time == null ? null : OffsetDateTime.of(time, OFFSET_SHANGHAI).format(OUTPUT_TIME);
	}

	private static BizException notFound() {
		return new BizException(HttpStatus.NOT_FOUND, "PARTY_NOT_FOUND", "饭局不存在或 ID 非法");
	}
}
