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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
				emptyIfNull(user.getNickname()),
				nullIfBlank(user.getAvatar()),
				emptyIfNull(user.getCollege()),
				emptyIfNull(user.getGrade()),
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
				emptyIfNull(user.getNickname()),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				verifiedEmail(user),
				emptyIfNull(user.getCollege()),
				emptyIfNull(user.getGrade()),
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
				// 并发首登时对方刚提交，普通快照读在 REPEATABLE READ 下看不到，用当前读兜底
				user = findByOpenidForUpdate(openid);
				if (user == null) {
					throw e;
				}
				Set<String> filled = fillMissing(user, request);
				if (!filled.isEmpty()) {
					updateLoginFields(user, filled);
				}
			}
		} else {
			Set<String> filled = fillMissing(user, request);
			if (!filled.isEmpty()) {
				updateLoginFields(user, filled);
			}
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

	private User findByOpenidForUpdate(String openid) {
		return userMapper.selectOne(new LambdaQueryWrapper<User>()
				.eq(User::getOpenid, openid)
				.last("FOR UPDATE"));
	}

	private Set<String> fillMissing(User user, WxLoginRequest request) {
		Set<String> filled = new HashSet<>();
		if (isBlank(user.getNickname()) && hasText(request.nickname())) {
			user.setNickname(request.nickname().trim());
			filled.add("nickname");
		}
		if (isBlank(user.getAvatar()) && hasText(request.avatarUrl())) {
			user.setAvatar(request.avatarUrl().trim());
			filled.add("avatar");
		}
		if (isBlank(user.getCollege()) && hasText(request.college())) {
			user.setCollege(request.college().trim());
			filled.add("college");
		}
		if (isBlank(user.getGrade()) && hasText(request.grade())) {
			user.setGrade(request.grade().trim());
			filled.add("grade");
		}
		return filled;
	}

	private void updateLoginFields(User user, Set<String> filled) {
		LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<User>().eq(User::getId, user.getId());
		if (filled.contains("nickname")) {
			update.set(User::getNickname, user.getNickname());
		}
		if (filled.contains("avatar")) {
			update.set(User::getAvatar, user.getAvatar());
		}
		if (filled.contains("college")) {
			update.set(User::getCollege, user.getCollege());
		}
		if (filled.contains("grade")) {
			update.set(User::getGrade, user.getGrade());
		}
		userMapper.update(null, update);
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

	private String emptyIfNull(String value) {
		return value == null ? "" : value;
	}

}
