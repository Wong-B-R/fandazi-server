package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.Canteen;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CanteenMapper extends BaseMapper<Canteen> {

	/** 锁住食堂行，串行化该食堂的集合牌编号分配。 */
	@Select("SELECT * FROM canteen WHERE id = #{id} FOR UPDATE")
	Canteen selectForUpdate(@Param("id") Long id);
}
