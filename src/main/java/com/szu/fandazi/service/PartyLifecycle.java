package com.szu.fandazi.service;

import com.szu.fandazi.entity.Party;

import java.time.LocalDateTime;

/**
 * 饭局生命周期的统一口径（集合助手版）：
 * - 结束时间：开饭后 75 分钟（与前端演示口径一致）；状态落库仍为 1/2 时也按时间派生 FINISHED；
 * - 开饭后到结束前为 RUNNING（不可再报名/调整窗口，但可以发消息、分享位置）；
 * - 群聊：进行中 READ_WRITE；结束后 24 小时内只读（READ_ONLY）；取消立即关闭（CLOSED）。
 */
public final class PartyLifecycle {

	public static final int RECRUITING = 1;
	public static final int FULL = 2;
	public static final int CANCELLED = 3;
	public static final int FINISHED = 4;

	/** 开饭后多少分钟算结束 */
	public static final int END_AFTER_MINUTES = 75;
	/** 结束后群聊保留只读多久 */
	public static final int READ_ONLY_HOURS_AFTER_END = 24;

	private PartyLifecycle() {
	}

	/** 派生状态：RECRUITING / FULL / RUNNING / CANCELLED / FINISHED。 */
	public static String status(Party party, LocalDateTime now) {
		if (party.getStatus() != null && party.getStatus() == CANCELLED) {
			return "CANCELLED";
		}
		if (party.getStatus() != null && party.getStatus() == FINISHED) {
			return "FINISHED";
		}
		LocalDateTime end = party.getMealTime().plusMinutes(END_AFTER_MINUTES);
		if (!now.isBefore(end)) {
			return "FINISHED";
		}
		if (!now.isBefore(party.getMealTime())) {
			return "RUNNING";
		}
		return party.getStatus() != null && party.getStatus() == FULL ? "FULL" : "RECRUITING";
	}

	/** 终态（已取消或已结束）。 */
	public static boolean terminal(Party party, LocalDateTime now) {
		String s = status(party, now);
		return "CANCELLED".equals(s) || "FINISHED".equals(s);
	}

	/** 有效的结束时间：已落库的 finished_at 优先，否则按开饭 + 75 分钟推导。 */
	public static LocalDateTime finishedAt(Party party, LocalDateTime now) {
		if (party.getFinishedAt() != null) {
			return party.getFinishedAt();
		}
		if ("FINISHED".equals(status(party, now))) {
			return party.getMealTime().plusMinutes(END_AFTER_MINUTES);
		}
		return null;
	}

	/** 群聊访问模式：READ_WRITE / READ_ONLY / CLOSED。 */
	public static String chatMode(Party party, LocalDateTime now) {
		String s = status(party, now);
		if ("CANCELLED".equals(s)) {
			return "CLOSED";
		}
		if ("FINISHED".equals(s)) {
			LocalDateTime end = finishedAt(party, now);
			return now.isBefore(end.plusHours(READ_ONLY_HOURS_AFTER_END)) ? "READ_ONLY" : "CLOSED";
		}
		return "READ_WRITE";
	}

	/** 群聊关闭时间（正常结束 + 24 小时）；进行中或取消为 null。 */
	public static LocalDateTime chatClosesAt(Party party, LocalDateTime now) {
		if (!"FINISHED".equals(status(party, now))) {
			return null;
		}
		return finishedAt(party, now).plusHours(READ_ONLY_HOURS_AFTER_END);
	}
}
