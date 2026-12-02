package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.TasteTag;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.MeResponse;
import com.szu.fandazi.dto.UpdateProfileRequest;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.entity.UserTaste;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.mapper.UserTasteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final UserTasteMapper userTasteMapper;
	private final PermissionService permissionService;

	public MeResponse getMe(Long userId) {
		User user = requireUser(userId);
		UserProfile profile = userProfileMapper.selectById(userId);
		int creditScore = profile == null || profile.getCreditScore() == null ? 100 : profile.getCreditScore();
		return new MeResponse(
				String.valueOf(user.getId()),
				user.getNickname(),
				user.getAvatar(),
				user.getCollege(),
				user.getGrade(),
				user.getVerifyStatus() != null && user.getVerifyStatus() == 2,
				creditScore,
				getTasteCodes(userId));
	}

	@Transactional
	public MeResponse updateProfile(Long userId, UpdateProfileRequest request) {
		requireUser(userId);
		userMapper.update(null, new LambdaUpdateWrapper<User>()
				.eq(User::getId, userId)
				.set(User::getNickname, request.nickname().trim())
				.set(User::getCollege, request.college().trim())
				.set(User::getGrade, request.grade().trim()));
		return getMe(userId);
	}

	public List<String> getTasteCodes(Long userId) {
		List<UserTaste> tastes = userTasteMapper.selectList(new LambdaQueryWrapper<UserTaste>()
				.eq(UserTaste::getUserId, userId)
				.orderByAsc(UserTaste::getId));
		return TasteTag.toCodes(tastes.stream().map(UserTaste::getTag).toList());
	}

	@Transactional
	public List<String> updateTastes(Long userId, List<String> codes) {
		requireUser(userId);
		LinkedHashSet<String> uniqueCodes = new LinkedHashSet<>(codes);
		List<UserTaste> rows = new ArrayList<>();
		for (String code : uniqueCodes) {
			UserTaste taste = new UserTaste();
			taste.setUserId(userId);
			taste.setTag(TasteTag.toDb(code));
			rows.add(taste);
		}
		userTasteMapper.delete(new LambdaQueryWrapper<UserTaste>().eq(UserTaste::getUserId, userId));
		for (UserTaste row : rows) {
			userTasteMapper.insert(row);
		}
		return getTasteCodes(userId);
	}

	public IdentityResponse getIdentity(Long userId) {
		User user = requireUser(userId);
		String blockedReason = permissionService.blockedReason(user);
		return new IdentityResponse(
				String.valueOf(user.getId()),
				user.getNickname(),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				isBlank(user.getCampusEmail()) ? null : user.getCampusEmail(),
				user.getCollege(),
				user.getGrade(),
				getTasteCodes(userId),
				blockedReason == null,
				blockedReason == null,
				blockedReason);
	}

	private User requireUser(Long userId) {
		User user = userMapper.selectById(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		return user;
	}

	private String verifyStatus(Integer value) {
		if (value == null) {
			return "UNVERIFIED";
		}
		return switch (value) {
			case 1 -> "PENDING";
			case 2 -> "APPROVED";
			case 3 -> "REJECTED";
			default -> "UNVERIFIED";
		};
	}

	private String accountStatus(Integer value) {
		if (value == null) {
			return "NORMAL";
		}
		return switch (value) {
			case 0 -> "BANNED";
			case 2 -> "RESTRICTED";
			default -> "NORMAL";
		};
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
