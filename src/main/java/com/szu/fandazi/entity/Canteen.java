package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 食堂（拆表后独立成表）。id 沿用原食堂编码，由管理员维护，不是自增。
 */
@Data
@TableName("canteen")
public class Canteen {

	@TableId(type = IdType.INPUT)
	private Long id;

	private String name;

	private String location;

	/** 1 启用 / 0 停用 */
	private Integer enabled;

	@TableField("cover_image_key")
	private String coverImageKey;

	@TableField("cover_updated_by")
	private Long coverUpdatedBy;

	@TableField("cover_updated_at")
	private LocalDateTime coverUpdatedAt;
}
