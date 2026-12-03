package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.TasteTag;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.MeResponse;
import com.szu.fandazi.dto.UpdateProfileRequest;
import com.szu.fandazi.dto.WxLoginRequest;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final PermissionService permissionService;

	public MeResponse getProfile(Long userId) {
		User user = requireUser(userId);
		UserProfile profile = userProfileMapper.selectById(userId);
		return new MeResponse(
				String.valueOf(user.getId()),
				nullIfBlank(user.getNickname()),
				nullIfBlank(user.getAvatar()),
				nullIfBlank(user.getCollege()),
				nullIfBlank(user.getGrade()),
				verifiedEmail(user),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				permissionService.profileCompleted(user),
				tastes(profile));
	}

	@Transactional
	public MeResponse updateProfile(Long userId, UpdateProfileRequest request) {
		User user = requireUser(userId);
		LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<User>().eq(User::getId, userId);
		boolean changed = false;
		if (hasText(request.nickname())) {
			update.set(User::getNickname, request.nickname().trim());
			changed = true;
		}
		if (hasText(request.college())) {
			update.set(User::getCollege, request.college().trim());
			changed = true;
		}
		if (hasText(request.grade())) {
			update.set(User::getGrade, request.grade().trim());
			changed = true;
		}
		if (!changed) {
			throw new BizException("至少提交一个资料字段");
		}
		userMapper.update(null, update);
		return getProfile(user.getId());
	}

	public List<String> getTasteTags(Long userId) {
		return tastes(userProfileMapper.selectById(userId));
	}

	@Transactional
	public List<String> updateTasteTags(Long userId, List<String> codes) {
		requireUser(userId);
		List<String> normalized = TasteTag.normalize(codes);
		int updated = userProfileMapper.updateTasteTags(userId, normalized);
		if (updated == 0) {
			UserProfile profile = new UserProfile();
			profile.setUserId(userId);
			profile.setCreditScore(100);
			profile.setViolationRecords("[]");
			profile.setTasteTags(normalized);
			try {
				userProfileMapper.insert(profile);
			} catch (DuplicateKeyException ignored) {
				userProfileMapper.updateTasteTags(userId, normalized);
			}
		}
		return normalized;
	}

	public IdentityResponse getIdentity(Long userId) {
		User user = requireUser(userId);
		UserProfile profile = userProfileMapper.selectById(userId);
		return new IdentityResponse(
				String.valueOf(user.getId()),
				nullIfBlank(user.getNickname()),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				verifiedEmail(user),
				nullIfBlank(user.getCollege()),
				nullIfBlank(user.getGrade()),
				tastes(profile),
				permissionService.profileCompleted(user));
	}

	@Transactional
	public User loginOrCreate(String openid, WxLoginRequest request) {
		User user = findByOpenid(openid);
		if (user == null) {
			user = new User();
			user.setOpenid(openid);
			user.setStatus(1);
			user.setVerifyStatus(0);
			user.setVerified(0);
			fillMissing(user, request);
			try {
				userMapper.insert(user);
			} catch (DuplicateKeyException e) {
				user = findByOpenid(openid);
				if (user == null) {
					throw e;
				}
				fillMissing(user, request);
				updateLoginFields(user);
			}
		} else if (fillMissing(user, request)) {
			updateLoginFields(user);
		}
		ensureProfile(user.getId());
		return user;
	}

	public User requireUser(Long userId) {
		User user = userMapper.selectById(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		return user;
	}

	private User findByOpenid(String openid) {
		return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getOpenid, openid));
	}

	private boolean fillMissing(User user, WxLoginRequest request) {
		boolean changed = false;
		if (isBlank(user.getNickname()) && hasText(request.nickname())) {
			user.setNickname(request.nickname().trim());
			changed = true;
		}
		if (isBlank(user.getAvatar()) && hasText(request.avatarUrl())) {
			user.setAvatar(request.avatarUrl().trim());
			changed = true;
		}
		if (isBlank(user.getCollege()) && hasText(request.college())) {
			user.setCollege(request.college().trim());
			changed = true;
		}
		if (isBlank(user.getGrade()) && hasText(request.grade())) {
			user.setGrade(request.grade().trim());
			changed = true;
		}
		return changed;
	}

	private void updateLoginFields(User user) {
		userMapper.update(null, new LambdaUpdateWrapper<User>()
				.eq(User::getId, user.getId())
				.set(User::getNickname, user.getNickname())
				.set(User::getAvatar, user.getAvatar())
				.set(User::getCollege, user.getCollege())
				.set(User::getGrade, user.getGrade()));
	}

	private void ensureProfile(Long userId) {
		if (userProfileMapper.selectById(userId) != null) {
			return;
		}
		UserProfile profile = new UserProfile();
		profile.setUserId(userId);
		profile.setCreditScore(100);
		profile.setViolationRecords("[]");
		profile.setTasteTags(List.of());
		try {
			userProfileMapper.insert(profile);
		} catch (DuplicateKeyException ignored) {
			// 并发首次登录时另一个请求已经创建
		}
	}

	private List<String> tastes(UserProfile profile) {
		if (profile == null || profile.getTasteTags() == null) {
			return List.of();
		}
		return profile.getTasteTags();
	}

	private String verifiedEmail(User user) {
		if (user.getVerifyStatus() == null || user.getVerifyStatus() != 2 || isBlank(user.getCampusEmail())) {
			return null;
		}
		return user.getCampusEmail();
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

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private String nullIfBlank(String value) {
		return isBlank(value) ? null : value;
	}

}
