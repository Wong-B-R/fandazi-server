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

	/** Campus/account eligibility is also used for cancellation and exit. */
    public User requireEligible(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw BizException.unauthorized("用户不存在");
        String reason = blockedReason(user);
        if (reason != null) throw BizException.forbidden(message(reason));
        return user;
    }

    public User requireParticipationEligible(Long userId) {
        User user = requireEligible(userId);
        if (!profileCompleted(user))
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.PROFILE_INCOMPLETE, "请先完善昵称、学院、年级");
        return user;
    }

    public boolean isEligible(User user) { return blockedReason(user) == null; }

    public String blockedReason(User user) {
        if (!Integer.valueOf(1).equals(user.getStatus()))
            return Integer.valueOf(0).equals(user.getStatus()) ? "ACCOUNT_BANNED" : "ACCOUNT_RESTRICTED";
        if (!Integer.valueOf(2).equals(user.getVerifyStatus()))
            return Integer.valueOf(1).equals(user.getVerifyStatus()) ? "PENDING_REVIEW"
                    : Integer.valueOf(3).equals(user.getVerifyStatus()) ? "REJECTED" : "NOT_VERIFIED";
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
