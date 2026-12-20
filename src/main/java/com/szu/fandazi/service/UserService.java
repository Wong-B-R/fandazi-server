package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.AuthDtos.IdentityView;
import com.szu.fandazi.dto.AuthDtos.ProfileView;
import com.szu.fandazi.dto.AuthDtos.UpdateProfileRequest;
import com.szu.fandazi.dto.AuthDtos.VerificationSubmitRequest;
import com.szu.fandazi.dto.AuthDtos.VerificationView;
import com.szu.fandazi.entity.CampusVerificationRequest;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.CampusVerificationMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.util.Dates;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 用户资料与校园认证（集合助手版：微信/邮箱认证改为证件人工审核）。
 */
@Service
@RequiredArgsConstructor
public class UserService {

	private final UserMapper userMapper;
    private final FoodImages images;
    private final AuditLog audit;
	private final UserProfileMapper userProfileMapper;
	private final CampusVerificationMapper campusVerificationMapper;
	private final PermissionService permissionService;
	private final NotificationService notificationService;

	/** 当前身份状态（/api/me/identity）。 */
	public IdentityView getIdentity(Long userId) {
		User user = permissionService.requireUser(userId);
		return identity(user);
	}

	/** 把用户实体转成身份视图（登录响应也会用）。 */
	public IdentityView identity(User user) {
		UserProfile profile = userProfileMapper.selectById(user.getId());
		return new IdentityView(
				String.valueOf(user.getId()),
				text(user.getNickname()),
				text(user.getAvatar()),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				user.getPhoneLast4(),
				creditScore(profile),
				permissionService.profileCompleted(user));
	}

	/** 我的资料（含最新校园认证申请）。 */
	public ProfileView getProfile(Long userId) {
		User user = permissionService.requireUser(userId);
		UserProfile profile = userProfileMapper.selectById(userId);
		CampusVerificationRequest latest = campusVerificationMapper.selectLatestByUser(userId);
		return new ProfileView(
				String.valueOf(user.getId()),
				text(user.getNickname()),
				text(user.getAvatar()),
				user.getPhoneLast4(),
				verifyStatus(user.getVerifyStatus()),
				accountStatus(user.getStatus()),
				creditScore(profile),
				permissionService.profileCompleted(user),
				latest == null ? null : verificationView(latest));
	}

	/** 修改基础资料：集合助手版只保留昵称和头像。 */
	@Transactional
	public ProfileView updateProfile(Long userId, UpdateProfileRequest request) {
		permissionService.requireUser(userId);
		if (request == null || (request.nickname() == null && request.avatarUrl() == null)) {
			throw BizException.fieldError("request", "REQUIRED", "至少提交一个资料字段");
		}
		LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<User>().eq(User::getId, userId);
		boolean changed = false;
		if (request.nickname() != null) {
			String nickname = request.nickname().trim();
			int length = nickname.codePointCount(0, nickname.length());
			if (length < 1 || length > 32) {
				throw BizException.fieldError("nickname", "OUT_OF_RANGE", "昵称需为 1～32 字");
			}
			update.set(User::getNickname, nickname);
			changed = true;
		}
		if (request.avatarUrl() != null) {
			String avatar = request.avatarUrl().trim();
			if (avatar.length() > 255) {
				throw BizException.fieldError("avatarUrl", "OUT_OF_RANGE", "头像地址最长 255 字符");
			}
			update.set(User::getAvatar, avatar);
			changed = true;
		}
		if (!changed) {
			throw BizException.fieldError("request", "REQUIRED", "至少提交一个资料字段");
		}
		userMapper.update(null, update);
		return getProfile(userId);
	}

	/** 提交校园认证（证件图片对象键，人工审核）。 */
	@Transactional
	public VerificationView submitVerification(Long userId, VerificationSubmitRequest request) {
		User user = userMapper.selectForUpdate(userId);
		if (user == null) {
			throw BizException.unauthorized("用户不存在");
		}
		if (Integer.valueOf(1).equals(user.getVerifyStatus())) {
			throw BizException.conflict(MeetingCodes.VERIFICATION_PENDING, "已有待审核的校园认证申请");
		}
		String school = request.schoolName().trim();
		if (school.codePointCount(0, school.length()) > 64) {
			throw BizException.fieldError("schoolName", "OUT_OF_RANGE", "学校名称最长 64 字");
		}
		String objectKey = request.documentObjectKey().trim();
		if (objectKey.codePointCount(0, objectKey.length()) > 512) {
			throw BizException.fieldError("documentObjectKey", "OUT_OF_RANGE", "证件图片对象键最长 512 字符");
		}
		images.checkOwner(userId, "CARD", objectKey);
        LocalDateTime now = Dates.now();
		CampusVerificationRequest entity = new CampusVerificationRequest();
		entity.setUserId(userId);
		entity.setDocumentType(request.documentType());
		entity.setSchoolName(school);
		entity.setDocumentObjectKey(objectKey);
		entity.setStatus("PENDING");
		entity.setSubmittedAt(now);
		entity.setPendingGuard(1);
		try {
			campusVerificationMapper.insert(entity);
		} catch (DuplicateKeyException e) {
			// (user_id, pending_guard) 唯一键兜底并发重复提交
			throw BizException.conflict(MeetingCodes.VERIFICATION_PENDING, "已有待审核的校园认证申请");
		}
		User patch = new User();
		patch.setId(userId);
		patch.setVerifyStatus(1);
		userMapper.updateById(patch);
		return verificationView(entity);
	}

	/** 我的最新一次校园认证申请（没有返回 null）。 */
	public VerificationView latestVerification(Long userId) {
		CampusVerificationRequest latest = campusVerificationMapper.selectLatestByUser(userId);
		return latest == null ? null : verificationView(latest);
	}

	/** 管理员审核校园认证：APPROVED 通过 / REJECTED 驳回，并给申请人写站内通知。 */
	@Transactional
	public VerificationView reviewVerification(Long adminId, Long requestId, String decision, String reason) {
		permissionService.requireAdmin(adminId);
		CampusVerificationRequest request = campusVerificationMapper.selectForUpdate(requestId);
		if (request == null) {
			throw new BizException(HttpStatus.NOT_FOUND, MeetingCodes.VERIFICATION_NOT_FOUND, "认证申请不存在");
		}
		if (!"PENDING".equals(request.getStatus())) {
			throw BizException.conflict(MeetingCodes.VERIFICATION_NOT_PENDING, "该申请已审核，不能重复处理");
		}
		String status = "APPROVED".equals(decision) ? "APPROVED" : "REJECTED";
		LocalDateTime now = Dates.now();
		campusVerificationMapper.update(null, new LambdaUpdateWrapper<CampusVerificationRequest>()
				.eq(CampusVerificationRequest::getId, requestId)
				.set(CampusVerificationRequest::getStatus, status)
				.set(CampusVerificationRequest::getReviewedBy, adminId)
				.set(CampusVerificationRequest::getReviewedAt, now)
				.set(CampusVerificationRequest::getPendingGuard, null));
		User patch = new User();
		patch.setId(request.getUserId());
		patch.setVerifyStatus("APPROVED".equals(status) ? 2 : 3);
		userMapper.updateById(patch);

		boolean approved = "APPROVED".equals(status);
		notificationService.notify(
				request.getUserId(),
				adminId,
				null,
				requestId,
				"CERT_RESULT",
				"cert:" + requestId + ":" + status,
				approved ? "校园认证已通过" : "校园认证未通过",
				approved ? "你的校园认证已通过，现在可以发起和加入饭局" : AuditLog.reason(reason),
				now);
		request.setStatus(status);
		request.setReviewedBy(adminId);
		request.setReviewedAt(now);
		request.setPendingGuard(null);
		return verificationView(request);
	}

	/** 确保用户有信用档案行（新用户首次登录时创建，信用分 100）。 */
	public void ensureProfile(Long userId) {
		if (userProfileMapper.selectById(userId) != null) {
			return;
		}
		UserProfile profile = new UserProfile();
		profile.setUserId(userId);
		profile.setCreditScore(100);
		profile.setViolationRecords(null);
		try {
			userProfileMapper.insert(profile);
		} catch (DuplicateKeyException ignored) {
			// 并发首次登录时另一个请求已创建
		}
	}

	private VerificationView verificationView(CampusVerificationRequest r) {
		return new VerificationView(
				String.valueOf(r.getId()),
				r.getStatus(),
				r.getDocumentType(),
				r.getSchoolName(),
				r.getDocumentObjectKey(),
				Dates.format(r.getSubmittedAt()),
				Dates.format(r.getReviewedAt()),
                "REJECTED".equals(r.getStatus()) ? audit.rejection("cert",r.getId()) : null);
	}

	private Integer creditScore(UserProfile profile) {
		return profile == null || profile.getCreditScore() == null ? 100 : profile.getCreditScore();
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

	private String text(String value) {
		return value == null ? "" : value;
	}
}
