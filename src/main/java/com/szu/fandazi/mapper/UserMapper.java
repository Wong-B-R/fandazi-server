package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {

	/** 按手机号摘要查用户（登录/注册用）。 */
	@Select("SELECT * FROM user WHERE phone_lookup_hash = #{hash} LIMIT 1")
	User selectByPhoneHash(@Param("hash") byte[] hash);

	/** 按旧微信 openid 查用户（保留微信登录兼容）。 */
	@Select("SELECT * FROM user WHERE openid = #{openid} LIMIT 1")
	User selectByOpenid(@Param("openid") String openid);

	/** 行锁查询：审核认证时与待审记录放在同一事务里。 */
	@Select("SELECT * FROM user WHERE id = #{id} FOR UPDATE")
	User selectForUpdate(@Param("id") Long id);
}
