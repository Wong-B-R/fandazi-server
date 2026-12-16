package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.SystemNotification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SystemNotificationMapper extends BaseMapper<SystemNotification> {

	/** 事件去重：同一收件人同一事件键只应存在一条。 */
	@Select("SELECT COUNT(*) FROM system_notification WHERE recipient_id = #{recipientId} AND event_key = #{eventKey}")
	int countByEvent(@Param("recipientId") Long recipientId, @Param("eventKey") String eventKey);
}
