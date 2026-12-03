package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface UserProfileMapper extends BaseMapper<UserProfile> {

	@Update("UPDATE user_profile SET taste_tags = "
			+ "#{tasteTags,typeHandler=com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler} "
			+ "WHERE user_id = #{userId}")
	int updateTasteTags(@Param("userId") Long userId, @Param("tasteTags") List<String> tasteTags);
}
