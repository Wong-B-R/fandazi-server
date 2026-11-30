package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserProfileMapper extends BaseMapper<UserProfile> {

    /**
     * 悲观锁查询用户画像，用于追加违规记录时锁定行
     */
    @Select("SELECT * FROM user_profile WHERE user_id = #{userId} FOR UPDATE")
    UserProfile selectByIdForUpdate(Long userId);
}
