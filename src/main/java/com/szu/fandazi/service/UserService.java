package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.TasteTag;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.MeResponse;
import com.szu.fandazi.dto.UpdateProfileRequest;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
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
				tastes(profile));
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
		return tastes(userProfileMapper.selectById(userId));
	}

	@Transactional
	public List<String> updateTastes(Long userId, List<String> codes) {
		requireUser(userId);
		List<String> normalized = TasteTag.normalize(codes);
		UserProfile profile = userProfileMapper.selectById(userId);
		if (profile == null) {
			profile = new UserProfile();
			profile.setUserId(userId);
			profile.setCreditScore(100);
			profile.setViolationRecords("[]");
			profile.setTasteTags(normalized);
			userProfileMapper.insert(profile);
		} else {
			profile.setTasteTags(normalized);
			userProfileMapper.updateById(profile);
		}
		return normalized;
	}

	public IdentityResponse getIdentity(Long userId) {
		User user = requireUser(userId);
		UserProfile profile = userProfileMapper.selectById(userId);
		String blockedReason = permissionService.blockedReason(user);
		return new IdentityResponse(
				String.valueOf(user.getId()),
				user.getNickname(),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				isBlank(user.getCampusEmail()) ? null : user.getCampusEmail(),
				user.getCollege(),
				user.getGrade(),
				tastes(profile),
				blockedReason == null,
				blockedReason == null,
				blockedReason);
	}

	private List<String> tastes(UserProfile profile) {
		if (profile == null || profile.getTasteTags() == null) {
			return List.of();
		}
		return profile.getTasteTags();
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
