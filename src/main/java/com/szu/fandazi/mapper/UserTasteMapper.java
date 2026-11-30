package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserTaste;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface UserTasteMapper extends BaseMapper<UserTaste> {

    /**
     * 查某个用户的口味标签，发起饭局返回 owner.tasteTags 用
     */
    @Select("SELECT tag FROM user_taste WHERE user_id = #{userId} ORDER BY id")
    List<String> selectTagsByUserId(Long userId);
}
