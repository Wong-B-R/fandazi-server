package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.Party;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PartyMapper extends BaseMapper<Party> {

	/** 锁住饭局行：加入/退出/取消/发消息/置顶都靠它串行化。 */
	@Select("SELECT * FROM party WHERE id = #{id} FOR UPDATE")
	Party selectForUpdate(@Param("id") Long id);

	/** 该食堂当前仍有效的集合牌编号（sign_active=1）。 */
	@Select("SELECT sign_no FROM party WHERE canteen_id = #{canteenId} AND sign_active = 1")
	List<String> listActiveSignNos(@Param("canteenId") Long canteenId);

	/**
	 * 该食堂有效集合牌的锁定读（当前读）。
	 * 发布饭局时已持有食堂行锁，但普通 SELECT 仍可能读到旧快照、算重号后撞唯一键，
	 * 所以分配牌号必须用当前读。
	 */
	@Select("SELECT sign_no FROM party WHERE canteen_id = #{canteenId} AND sign_active = 1 FOR UPDATE")
	List<String> listActiveSignNosForUpdate(@Param("canteenId") Long canteenId);

	/** 满员：1 -> 2（只有报名中才转满员）。 */
	@Update("UPDATE party SET status = 2 WHERE id = #{id} AND status = 1")
	int markFull(@Param("id") Long id);

	/** 有人退出后恢复报名中：2 -> 1。 */
	@Update("UPDATE party SET status = 1 WHERE id = #{id} AND status = 2")
	int markRecruiting(@Param("id") Long id);

	/** 取消：状态 3、写取消时间、释放集合牌编号。 */
	@Update("UPDATE party SET status = 3, cancelled_at = #{now}, sign_no = NULL, sign_active = NULL " +
			"WHERE id = #{id} AND status IN (1,2)")
	int markCancelled(@Param("id") Long id, @Param("now") LocalDateTime now);

	/** 结束：状态 4、写结束时间、释放集合牌编号。 */
	@Update("UPDATE party SET status = 4, finished_at = #{finishedAt}, sign_no = NULL, sign_active = NULL " +
			"WHERE id = #{id} AND status IN (1,2)")
	int markFinished(@Param("id") Long id, @Param("finishedAt") LocalDateTime finishedAt);

	/** 到点应结束的饭局（meal_time + 75 分钟 <= now）。 */
	@Select("SELECT * FROM party WHERE status IN (1,2) AND meal_time <= #{cutoff} ORDER BY id")
	List<Party> listDueForFinish(@Param("cutoff") LocalDateTime cutoff);

	/** 推进群聊序号（调用方已持有该 party 行锁）。 */
	@Update("UPDATE party SET chat_last_seq = #{seq} WHERE id = #{id}")
	int updateChatLastSeq(@Param("id") Long id, @Param("seq") Long seq);
}
