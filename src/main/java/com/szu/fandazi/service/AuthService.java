package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.AuthDtos.LoginResponse;
import com.szu.fandazi.dto.AuthDtos.PhoneCodeData;
import com.szu.fandazi.dto.AuthDtos.PhoneLoginRequest;
import com.szu.fandazi.dto.AuthDtos.WxLoginRequest;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.JwtUtil;
import com.szu.fandazi.util.PhoneHash;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录服务（集合助手版）：
 * - 手机号 + 验证码登录（本地/测试环境验证码固定 123456，不真实发短信）；
 * - 保留旧微信一键登录用于兼容。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

	private static final String DEFAULT_NICKNAME = "新饭搭子";

	private final UserMapper userMapper;
	private final UserService userService;
	private final WxAuthService wxAuthService;
	private final JwtUtil jwtUtil;

	@Value("${fandazi.phone.pepper:${jwt.secret}}")
	private String phonePepper;

	@Value("${fandazi.phone.mock-code:123456}")
	private String mockCode;
    private final org.springframework.core.env.Environment environment;

	@Value("${fandazi.phone.code-ttl-seconds:300}")
	private long codeTtlSeconds;

	@Value("${fandazi.phone.resend-seconds:60}")
	private long resendSeconds;

	/** 手机号 -> 验证码（单机内存实现；课程演示够用，重启即失效）。 */
	private final Map<String, CodeEntry> codes = new ConcurrentHashMap<>();

	private record CodeEntry(String code, LocalDateTime expiresAt, LocalDateTime resendAt) {
	}

	/** 发送手机验证码（本地固定 123456）。 */
	public PhoneCodeData sendCode(String rawPhone) {
        if (!environment.matchesProfiles("local","test","mysql-it"))
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE,"SMS_NOT_CONFIGURED","未配置短信服务");
		String phone = rawPhone.trim();
		LocalDateTime now = Dates.now();
		CodeEntry current = codes.get(phone);
		if (current != null && now.isBefore(current.resendAt())) {
			throw new BizException(HttpStatus.TOO_MANY_REQUESTS, MeetingCodes.PHONE_CODE_RATE_LIMITED, "验证码发送过于频繁，请稍后再试");
		}
		LocalDateTime expiresAt = now.plusSeconds(codeTtlSeconds);
		LocalDateTime resendAt = now.plusSeconds(resendSeconds);
		codes.put(phone, new CodeEntry(mockCode, expiresAt, resendAt));
		return new PhoneCodeData(Dates.format(expiresAt), Dates.format(resendAt));
	}

	/** 手机号 + 验证码登录；首次登录自动创建账号。 */
	public LoginResponse phoneLogin(PhoneLoginRequest request) {
		String phone = request.phone().trim();
		LocalDateTime now = Dates.now();
		CodeEntry entry = codes.get(phone);
		if (entry == null || !now.isBefore(entry.expiresAt())) {
			throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.PHONE_CODE_EXPIRED, "验证码已过期，请重新获取");
		}
		if (!entry.code().equals(request.code().trim())) {
			throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.PHONE_CODE_INVALID, "验证码不正确");
		}
		codes.remove(phone);

		byte[] hash = PhoneHash.hash(phone, phonePepper);
		User user = userMapper.selectByPhoneHash(hash);
		if (user == null) {
			User incoming = new User();
			incoming.setPhoneLookupHash(hash);
			incoming.setPhoneLast4(phone.substring(phone.length() - 4));
			incoming.setPhoneVerifiedAt(now);
			incoming.setNickname(DEFAULT_NICKNAME);
			incoming.setAvatar("");
			incoming.setRole("USER");
			incoming.setVerifyStatus(0);
			incoming.setStatus(1);
			incoming.setCreatedAt(now);
			try {
				userMapper.insert(incoming);
			} catch (DuplicateKeyException race) {
				incoming = userMapper.selectByPhoneHash(hash);
				if (incoming == null) {
					throw race;
				}
			}
			user = incoming;
			userService.ensureProfile(user.getId());
		} else if (user.getPhoneLast4() == null || user.getPhoneVerifiedAt() == null) {
			User patch = new User();
			patch.setId(user.getId());
			patch.setPhoneLookupHash(hash);
			patch.setPhoneLast4(phone.substring(phone.length() - 4));
			patch.setPhoneVerifiedAt(now);
			userMapper.updateById(patch);
		}
		if (user.getStatus() != null && !Integer.valueOf(1).equals(user.getStatus())) {
			throw BizException.forbidden("账户状态异常");
		}
		return tokenResponse(user);
	}

	/** 微信一键登录（兼容旧接口）。 */
	public LoginResponse wxLogin(WxLoginRequest request) {
		String openid = wxAuthService.resolveOpenid(request.code());
		User user = userMapper.selectByOpenid(openid);
		LocalDateTime now = Dates.now();
		if (user == null) {
			User incoming = new User();
			incoming.setOpenid(openid);
			incoming.setNickname(request.nickname() == null || request.nickname().isBlank()
					? DEFAULT_NICKNAME : request.nickname().trim());
			incoming.setAvatar(request.avatarUrl() == null ? "" : request.avatarUrl().trim());
			incoming.setRole("USER");
			incoming.setVerifyStatus(0);
			incoming.setStatus(1);
			incoming.setCreatedAt(now);
			try {
				userMapper.insert(incoming);
			} catch (DuplicateKeyException race) {
				incoming = userMapper.selectByOpenid(openid);
			}
			user = incoming;
			if (user == null) {
				throw new IllegalStateException("微信登录创建账号失败");
			}
			userService.ensureProfile(user.getId());
		} else {
			User patch = new User();
			patch.setId(user.getId());
			boolean change = false;
			if (request.nickname() != null && !request.nickname().isBlank()) {
				patch.setNickname(request.nickname().trim());
				change = true;
			}
			if (request.avatarUrl() != null && !request.avatarUrl().isBlank()) {
				patch.setAvatar(request.avatarUrl().trim());
				change = true;
			}
			if (change) {
				userMapper.updateById(patch);
				if (patch.getNickname() != null) {
					user.setNickname(patch.getNickname());
				}
				if (patch.getAvatar() != null) {
					user.setAvatar(patch.getAvatar());
				}
			}
			userService.ensureProfile(user.getId());
		}
		if (user.getStatus() != null && !Integer.valueOf(1).equals(user.getStatus())) {
			throw BizException.forbidden("账户状态异常");
		}
		return tokenResponse(user);
	}

	private LoginResponse tokenResponse(User user) {
		var identity = userService.identity(user);
		return new LoginResponse(
				jwtUtil.createToken(user.getId()),
				"Bearer",
				JwtUtil.EXPIRE_SECONDS,
				String.valueOf(user.getId()),
				identity.profileCompleted(),
				identity);
	}
}
