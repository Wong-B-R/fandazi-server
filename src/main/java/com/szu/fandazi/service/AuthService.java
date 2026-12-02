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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

	private static final String CAMPUS_CODE_KEY = "campus:code:";
	private static final Duration CAMPUS_CODE_TTL = Duration.ofMinutes(10);

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final WxAuthService wxAuthService;
	private final JwtUtil jwtUtil;
	private final StringRedisTemplate redisTemplate;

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
		redisTemplate.opsForValue().set(CAMPUS_CODE_KEY + email, code, CAMPUS_CODE_TTL);
		log.info("校园邮箱验证码 email={}, code={}", email, code);
	}

	@Transactional
	public void verifyCampus(Long userId, String email, String code) {
		String cached = redisTemplate.opsForValue().getAndDelete(CAMPUS_CODE_KEY + email);
		if (cached == null || !cached.equals(code)) {
			throw new BizException("验证码错误或已过期");
		}
		requireUser(userId);
		userMapper.update(null, new LambdaUpdateWrapper<User>()
				.eq(User::getId, userId)
				.set(User::getCampusEmail, email)
				.set(User::getVerified, 1)
				.set(User::getVerifyStatus, 2));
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
