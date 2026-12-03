package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.CampusEmailCodeData;
import com.szu.fandazi.dto.CampusVerifyResponse;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.WxLoginRequest;
import com.szu.fandazi.dto.WxLoginResponse;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

	private static final Duration CODE_TTL = Duration.ofMinutes(5);
	private static final Duration COOLDOWN_TTL = Duration.ofSeconds(60);
	private static final int MAX_ATTEMPTS = 5;
	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private static final String CODE_KEY_PREFIX = "campus:code:";
	private static final String ATTEMPTS_KEY_PREFIX = "campus:attempts:";
	private static final String COOLDOWN_KEY_PREFIX = "campus:cooldown:";

	private final UserMapper userMapper;
	private final UserService userService;
	private final WxAuthService wxAuthService;
	private final JwtUtil jwtUtil;
	private final StringRedisTemplate stringRedisTemplate;
	private final MailService mailService;

	public WxLoginResponse wxLogin(WxLoginRequest request) {
		String openid = wxAuthService.resolveOpenid(request.code());
		User user = userService.loginOrCreate(openid, request);
		if (user.getStatus() != null && user.getStatus() != 1) {
			throw BizException.forbidden("账户状态异常");
		}
		IdentityResponse identity = userService.getIdentity(user.getId());
		return new WxLoginResponse(
				jwtUtil.createToken(user.getId()),
				"Bearer",
				JwtUtil.EXPIRE_SECONDS,
				String.valueOf(user.getId()),
				identity.profileCompleted(),
				identity);
	}

	public CampusEmailCodeData sendCode(Long userId, String rawEmail) {
		User user = userService.requireUser(userId);
		String email = normalizeEmail(rawEmail);
		if (user.getVerifyStatus() != null && user.getVerifyStatus() == 2) {
			throw new BizException(HttpStatus.CONFLICT, ErrorCode.ALREADY_VERIFIED, "当前账号已完成校园认证");
		}
		User owner = findByCampusEmail(email);
		if (owner != null && !owner.getId().equals(userId)) {
			throw new BizException(HttpStatus.CONFLICT, ErrorCode.CAMPUS_EMAIL_IN_USE, "该校园邮箱已被其他账号认证");
		}
		String cooldownKey = cooldownKey(userId);
		Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(cooldownKey, "1", COOLDOWN_TTL);
		if (!Boolean.TRUE.equals(acquired)) {
			throw new BizException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.EMAIL_CODE_RATE_LIMITED, "发送过于频繁，请稍后再试");
		}
		String code = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
		stringRedisTemplate.opsForValue().set(codeKey(userId, email), code, CODE_TTL);
		stringRedisTemplate.delete(attemptsKey(userId, email));
		try {
			mailService.sendCampusCode(email, code);
		} catch (Exception e) {
			stringRedisTemplate.delete(cooldownKey);
			stringRedisTemplate.delete(codeKey(userId, email));
			log.error("发送校园邮箱验证码失败 email={}", email, e);
			throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "验证码发送失败，请稍后重试");
		}
		return new CampusEmailCodeData(email, (int) CODE_TTL.toSeconds(), (int) COOLDOWN_TTL.toSeconds());
	}

	@Transactional
	public CampusVerifyResponse verifyCampus(Long userId, String rawEmail, String code) {
		User user = userMapper.selectForUpdate(userId);
        if (user == null) throw BizException.unauthorized("用户不存在");
		String email = normalizeEmail(rawEmail);
		if (user.getVerifyStatus() != null && user.getVerifyStatus() == 2) {
			if (email.equalsIgnoreCase(user.getCampusEmail())) {
				deleteCodeAfterCommit(userId, email);
				return new CampusVerifyResponse("APPROVED", email);
			}
			throw new BizException(HttpStatus.CONFLICT, ErrorCode.ALREADY_VERIFIED, "当前账号已完成校园认证");
		}
		User owner = findByCampusEmail(email);
		if (owner != null && !owner.getId().equals(userId)) {
			throw new BizException(HttpStatus.CONFLICT, ErrorCode.CAMPUS_EMAIL_IN_USE, "该校园邮箱已被其他账号认证");
		}
		String stored = stringRedisTemplate.opsForValue().get(codeKey(userId, email));
		if (stored == null) {
			throw new BizException(HttpStatus.BAD_REQUEST, ErrorCode.VERIFY_CODE_EXPIRED, "验证码已过期，请重新获取");
		}
		if (!stored.equals(code)) {
			Long attempts = stringRedisTemplate.opsForValue().increment(attemptsKey(userId, email));
			stringRedisTemplate.expire(attemptsKey(userId, email), CODE_TTL);
			if (attempts != null && attempts >= MAX_ATTEMPTS) {
				stringRedisTemplate.delete(codeKey(userId, email));
				stringRedisTemplate.delete(attemptsKey(userId, email));
				throw new BizException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.VERIFY_ATTEMPTS_EXCEEDED, "验证码错误次数过多，请重新获取");
			}
			throw new BizException(HttpStatus.BAD_REQUEST, ErrorCode.VERIFY_CODE_INVALID, "验证码错误");
		}
		try {
			userMapper.update(null, new LambdaUpdateWrapper<User>()
					.eq(User::getId, userId)
					.set(User::getCampusEmail, email)
					.set(User::getVerified, 1)
					.set(User::getVerifyStatus, 2));
		} catch (DuplicateKeyException e) {
			throw new BizException(HttpStatus.CONFLICT, ErrorCode.CAMPUS_EMAIL_IN_USE, "该校园邮箱已被其他账号认证");
		}
		deleteCodeAfterCommit(userId, email);
		return new CampusVerifyResponse("APPROVED", email);
	}

	private User findByCampusEmail(String email) {
		return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getCampusEmail, email));
	}

	private void deleteCodeAfterCommit(Long userId, String email) {
		Runnable cleanup = () -> {
			try {
				stringRedisTemplate.delete(codeKey(userId, email));
				stringRedisTemplate.delete(attemptsKey(userId, email));
			} catch (Exception e) {
				log.warn("校园认证已提交，但清理验证码失败 userId={}, email={}", userId, email, e);
			}
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					cleanup.run();
				}
			});
		} else {
			cleanup.run();
		}
	}

	private String normalizeEmail(String email) {
		return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
	}

	private String codeKey(Long userId, String email) {
		return CODE_KEY_PREFIX + userId + ":" + email;
	}

	private String attemptsKey(Long userId, String email) {
		return ATTEMPTS_KEY_PREFIX + userId + ":" + email;
	}

	private String cooldownKey(Long userId) {
		return COOLDOWN_KEY_PREFIX + userId;
	}

}
