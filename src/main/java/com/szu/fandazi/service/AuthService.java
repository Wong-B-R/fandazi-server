package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.WxLoginRequest;
import com.szu.fandazi.dto.WxLoginResponse;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

	private static final Duration CODE_TTL = Duration.ofMinutes(10);

	private static final String CODE_KEY_PREFIX = "campus:code:";

	private static final DefaultRedisScript<Long> VERIFY_SCRIPT = new DefaultRedisScript<>(
			"if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
			Long.class);

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final WxAuthService wxAuthService;
	private final JwtUtil jwtUtil;
	private final StringRedisTemplate stringRedisTemplate;

	@Transactional
	public WxLoginResponse wxLogin(WxLoginRequest request) {
		String openid = wxAuthService.resolveOpenid(request.code());
		User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getOpenid, openid));
		if (user == null) {
			user = new User();
			user.setOpenid(openid);
			user.setNickname("");
			user.setAvatar("");
			user.setCollege("");
			user.setGrade("");
			user.setVerified(0);
			user.setStatus(1);
			user.setVerifyStatus(0);
			userMapper.insert(user);
		}
		if (userProfileMapper.selectById(user.getId()) == null) {
			UserProfile profile = new UserProfile();
			profile.setUserId(user.getId());
			profile.setCreditScore(100);
			profile.setViolationRecords("[]");
			profile.setTasteTags(List.of());
			userProfileMapper.insert(profile);
		}
		boolean needProfile = isBlank(user.getNickname())
				|| isBlank(user.getCollege())
				|| isBlank(user.getGrade());
		return new WxLoginResponse(jwtUtil.createToken(user.getId()), needProfile);
	}

	public void sendCode(Long userId, String email) {
		requireUser(userId);
		String code = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
		stringRedisTemplate.opsForValue().set(key(email), code, CODE_TTL);
		log.info("校园邮箱验证码 email={}, code={}", email, code);
	}

	@Transactional
	public void verifyCampus(Long userId, String email, String code) {
		Long matched = stringRedisTemplate.execute(
				VERIFY_SCRIPT,
				Collections.singletonList(key(email)),
				code);
		if (matched == null || matched != 1L) {
			throw new BizException("验证码错误或已过期");
		}
		requireUser(userId);
		try {
			userMapper.update(null, new LambdaUpdateWrapper<User>()
					.eq(User::getId, userId)
					.set(User::getCampusEmail, email)
					.set(User::getVerified, 1)
					.set(User::getVerifyStatus, 2));
		} catch (DuplicateKeyException e) {
			throw new BizException("该校园邮箱已被其他账号认证");
		}
	}

	private String key(String email) {
		return CODE_KEY_PREFIX + email;
	}

	private User requireUser(Long userId) {
		User user = userMapper.selectById(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		return user;
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
