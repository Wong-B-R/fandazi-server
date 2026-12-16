package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 账号与校园认证相关的准入判断（集合助手版）。
 * 与旧版不同：新库没有 college/grade 字段，发起/加入只需要「账号正常 + 校园认证通过」。
 */
@Service
@RequiredArgsConstructor
public class PermissionService {

	private final UserMapper userMapper;

	/** 取当前登录用户；不存在按未登录处理。 */
	public User requireUser(Long userId) {
		User user = userMapper.selectById(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		return user;
	}

	/** 账号正常（status=1）且校园认证通过（verify_status=2），否则 403。 */
	public User requireEligible(Long userId) {
		User user = requireUser(userId);
		String reason = blockedReason(user);
		if (reason != null) {
			throw BizException.forbidden(message(reason));
		}
		return user;
	}

	/** 重审期间仍可退出或取消原有饭局。 */
	public void requireActiveAccount(Long userId) {
		if (!Integer.valueOf(1).equals(requireUser(userId).getStatus())) {
			throw BizException.forbidden("账号不可用");
		}
	}

	/** 管理端操作：只有 role=ADMIN 允许。 */
	public User requireAdmin(Long userId) {
		User user = requireUser(userId);
		if (!"ADMIN".equals(user.getRole()) || !Integer.valueOf(1).equals(user.getStatus())) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.PERMISSION_DENIED, "需要管理员权限");
		}
		return user;
	}

	public boolean isEligible(User user) {
		return blockedReason(user) == null;
	}

	/** 返回不可参与的原因码；null 表示可参与。 */
	public String blockedReason(User user) {
		if (!Integer.valueOf(1).equals(user.getStatus())) {
			return Integer.valueOf(0).equals(user.getStatus()) ? "ACCOUNT_BANNED" : "ACCOUNT_RESTRICTED";
		}
		if (!Integer.valueOf(2).equals(user.getVerifyStatus())) {
			return switch (user.getVerifyStatus() == null ? 0 : user.getVerifyStatus()) {
				case 1 -> "PENDING_REVIEW";
				case 3 -> "REJECTED";
				default -> "NOT_VERIFIED";
			};
		}
		return null;
	}

	/** 资料是否算完整：新库已经没有学院/年级，只要求昵称非空。 */
	public boolean profileCompleted(User user) {
		return user != null && user.getNickname() != null && !user.getNickname().isBlank();
	}

	public String message(String reason) {
		return switch (reason) {
			case "ACCOUNT_BANNED" -> "账户已被封禁";
			case "ACCOUNT_RESTRICTED" -> "账户已被限制";
			case "NOT_VERIFIED" -> "请先完成校园认证";
			case "PENDING_REVIEW" -> "校园认证审核中";
			case "REJECTED" -> "校园认证未通过";
			default -> "当前账户不可进行该操作";
		};
	}

	/** 兼容旧命名。 */
	public User requireParticipationEligible(Long userId) {
		return requireEligible(userId);
	}
}
