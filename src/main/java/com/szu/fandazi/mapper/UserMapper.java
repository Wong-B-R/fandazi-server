package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserMapper extends BaseMapper<User> {
    // One unique-key write serializes first login without duplicate-key lock upgrades.
    // Each existing field is filled only when it is still blank under the write lock.
    @Insert("INSERT INTO user (openid,nickname,avatar,college,grade,verified,status,verify_status) "
            + "VALUES (#{openid},COALESCE(#{nickname},''),COALESCE(#{avatar},''),COALESCE(#{college},''),COALESCE(#{grade},''),0,1,0) "
            + "ON DUPLICATE KEY UPDATE "
            + "nickname=IF(TRIM(COALESCE(nickname,''))='',VALUES(nickname),nickname), "
            + "avatar=IF(TRIM(COALESCE(avatar,''))='',VALUES(avatar),avatar), "
            + "college=IF(TRIM(COALESCE(college,''))='',VALUES(college),college), "
            + "grade=IF(TRIM(COALESCE(grade,''))='',VALUES(grade),grade)")
    int upsertLoginFields(User user);

    @Select("SELECT * FROM user WHERE id = #{id} FOR UPDATE")
    User selectForUpdate(@Param("id") Long id);

}
