package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.WxLoginRequest;
import com.szu.fandazi.dto.WxLoginResponse;
import com.szu.fandazi.entity.EmailCode;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.EmailCodeMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

	private final UserMapper userMapper;
	private final UserProfileMapper userProfileMapper;
	private final EmailCodeMapper emailCodeMapper;
	private final WxAuthService wxAuthService;
	private final JwtUtil jwtUtil;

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
			user.setCampusEmail("");
			user.setVerified(0);
			user.setStatus(1);
			user.setVerifyStatus(0);
			userMapper.insert(user);
		}
		if (userProfileMapper.selectById(user.getId()) == null) {
			UserProfile profile = new UserProfile();
			profile.setUserId(user.getId());
			profile.setCreditScore(100);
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
		EmailCode emailCode = new EmailCode();
		emailCode.setEmail(email);
		emailCode.setCode(code);
		emailCode.setExpireAt(LocalDateTime.now().plusMinutes(10));
		emailCode.setUsed(0);
		emailCodeMapper.insert(emailCode);
		log.info("校园邮箱验证码 email={}, code={}", email, code);
	}

	@Transactional
	public void verifyCampus(Long userId, String email, String code) {
		EmailCode latest = emailCodeMapper.selectOne(new LambdaQueryWrapper<EmailCode>()
				.eq(EmailCode::getEmail, email)
				.eq(EmailCode::getUsed, 0)
				.gt(EmailCode::getExpireAt, LocalDateTime.now())
				.orderByDesc(EmailCode::getCreatedAt)
				.last("LIMIT 1"));
		if (latest == null || !latest.getCode().equals(code)) {
			throw new BizException("验证码错误或已过期");
		}
		int updated = emailCodeMapper.update(null, new LambdaUpdateWrapper<EmailCode>()
				.eq(EmailCode::getId, latest.getId())
				.eq(EmailCode::getUsed, 0)
				.set(EmailCode::getUsed, 1));
		if (updated == 0) {
			throw new BizException("验证码已使用，请重新获取");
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
