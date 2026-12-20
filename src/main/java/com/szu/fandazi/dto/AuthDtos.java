package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 账号相关请求/响应。集合助手版把登录改为手机号验证码，
 * 校园认证改为「证件人工审核」；旧的微信登录保留用于兼容。
 */
public final class AuthDtos {

	private AuthDtos() {
	}

	/** 发送手机验证码请求。 */
	public record PhoneCodeRequest(
			@NotBlank(message = "phone 不能为空")
			@Pattern(regexp = "^1\\d{10}$", message = "请输入 11 位手机号")
			String phone) {
	}

	/** 验证码发送结果（本地/测试环境验证码固定为 123456，不真实发短信）。 */
	public record PhoneCodeData(String expiresAt, String resendAt) {
	}

	/** 手机号 + 验证码登录请求。 */
	public record PhoneLoginRequest(
			@NotBlank(message = "phone 不能为空")
			@Pattern(regexp = "^1\\d{10}$", message = "请输入 11 位手机号")
			String phone,
			@NotBlank(message = "code 不能为空")
			@Pattern(regexp = "^\\d{6}$", message = "验证码为 6 位数字")
			String code) {
	}

	/** 微信一键登录请求（兼容旧接口；昵称/头像可选）。 */
	public record WxLoginRequest(
			@NotBlank(message = "code 不能为空")
			String code,
			String nickname,
			String avatarUrl) {
	}

	/** 登录响应。 */
	public record LoginResponse(
			String token,
			String tokenType,
			long expiresIn,
			String userId,
			boolean profileCompleted,
			IdentityView identity) {
	}

	/** 当前身份状态（/api/me/identity）。 */
	public record IdentityView(
			String userId,
			String nickname,
			String avatarUrl,
			String verifyStatus,
			String accountStatus,
			String phoneLast4,
			Integer creditScore,
			boolean profileCompleted) {
	}

	/** 我的资料（/api/me/profile）。 */
	public record ProfileView(
			String userId,
			String nickname,
			String avatarUrl,
			String phoneLast4,
			String verifyStatus,
			String accountStatus,
			Integer creditScore,
			boolean profileCompleted,
			VerificationView verification) {
	}

	/** 修改基础资料（集合助手版只保留昵称/头像）。 */
	public record UpdateProfileRequest(String nickname, String avatarUrl) {
	}

	/** 提交校园认证（证件审核）请求。 */
	public record VerificationSubmitRequest(
			@NotBlank(message = "documentType 不能为空")
			@Pattern(regexp = "STUDENT_ID|CAMPUS_CARD", message = "documentType 只能是 STUDENT_ID 或 CAMPUS_CARD")
			String documentType,
			@NotBlank(message = "schoolName 不能为空")
			String schoolName,
			@NotBlank(message = "documentObjectKey 不能为空")
			String documentObjectKey) {
	}

	/** 校园认证申请视图。 */
	public record VerificationView(
			String requestId,
			String status,
			String documentType,
			String schoolName,
			String documentObjectKey,
			String submittedAt,
			String reviewedAt, String reason) {
	}

	/** 管理员审核校园认证请求体。 */
	public record VerificationReviewRequest(
			@NotBlank(message = "decision 不能为空")
			@Pattern(regexp = "APPROVED|REJECTED", message = "decision 只能是 APPROVED 或 REJECTED")
			String decision, String reason) {
	}
}
