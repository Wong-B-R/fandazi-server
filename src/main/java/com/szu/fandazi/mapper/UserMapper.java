package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    /**
     * 发起饭局前查发起人资料 / 认证状态。
     * 只取库里真实存在的列，避免队友还没执行 week2 的 ALTER 时报错。
     */
    @Select("SELECT id, openid, nickname, avatar, college, grade, campus_email, verified, credit_score " +
            "FROM `user` WHERE id = #{userId}")
    User selectAccountById(Long userId);
}
