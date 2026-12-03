package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PermissionService {

	private final UserMapper userMapper;

	public User requireEligible(Long userId) {
		User user = userMapper.selectById(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		String reason = blockedReason(user);
		if (reason != null) {
			if ("PROFILE_INCOMPLETE".equals(reason)) {
				throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.PROFILE_INCOMPLETE, message(reason));
			}
			throw BizException.forbidden(message(reason));
		}
		return user;
	}

	public boolean isEligible(User user) {
		return blockedReason(user) == null;
	}

	/**
	 * 账户问题优先于认证问题。
	 */
	public String blockedReason(User user) {
		if (user.getStatus() != null) {
			if (user.getStatus() == 0) {
				return "ACCOUNT_BANNED";
			}
			if (user.getStatus() == 2) {
				return "ACCOUNT_RESTRICTED";
			}
		}
		Integer verify = user.getVerifyStatus();
		if (verify == null || verify == 0) {
			return "NOT_VERIFIED";
		}
		if (verify == 1) {
			return "PENDING_REVIEW";
		}
		if (verify == 3) {
			return "REJECTED";
		}
		if (!profileCompleted(user)) {
			return "PROFILE_INCOMPLETE";
		}
		return null;
	}

	public boolean profileCompleted(User user) {
		return hasText(user.getNickname()) && hasText(user.getCollege()) && hasText(user.getGrade());
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	public String message(String reason) {
		return switch (reason) {
			case "ACCOUNT_BANNED" -> "账户已被封禁";
			case "ACCOUNT_RESTRICTED" -> "账户已被限制";
			case "NOT_VERIFIED" -> "请先完成校园认证";
			case "PENDING_REVIEW" -> "校园认证审核中";
			case "REJECTED" -> "校园认证未通过";
			case "PROFILE_INCOMPLETE" -> "请先完善个人资料";
			default -> "当前账户不可进行该操作";
		};
	}

}
