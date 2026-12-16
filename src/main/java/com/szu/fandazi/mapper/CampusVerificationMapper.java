package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.CampusVerificationRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CampusVerificationMapper extends BaseMapper<CampusVerificationRequest> {

	/** 查某用户最新一次认证申请（我的页面展示状态）。 */
	@Select("SELECT * FROM campus_verification_request WHERE user_id = #{userId} ORDER BY submitted_at DESC, id DESC LIMIT 1")
	CampusVerificationRequest selectLatestByUser(@Param("userId") Long userId);

	/** 审核时锁定申请记录。 */
	@Select("SELECT * FROM campus_verification_request WHERE id = #{id} FOR UPDATE")
	CampusVerificationRequest selectForUpdate(@Param("id") Long id);
}
