package com.szu.fandazi.service;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 快捷短句白名单（版本化）。当前只有版本 1：
 * 五类 常用 / 集合 / 排队 / 找座 / 回应，编码 G{组}_{序号}，与前端模拟数据一致。
 * 历史版本保留在库里（phrase_version），这里只校验当前版本。
 */
public final class PhraseCatalog {

	public static final int CURRENT_VERSION = 1;

	private static final Pattern CODE_PATTERN = Pattern.compile("^G(\\d+)_(\\d+)$");

	private static final List<List<String>> GROUPS = List.of(
			List.of("我出发了", "我到了", "马上就到", "等等我", "大家在哪", "没找到你们", "你们先吃", "收到啦"),
			List.of("我在集合点", "已经看到你们了", "请展示集合牌", "我正在展示集合牌", "还有多久到", "我可能会迟到"),
			List.of("正在排队", "队伍有点长", "马上打好饭", "已经打好饭", "大家各自打饭", "一起排队吗"),
			List.of("正在找座位", "找到座位了", "帮我占个座", "已经占好座位", "这里没有空位", "我们换个位置"),
			List.of("好的", "收到", "谢谢", "没关系", "辛苦啦", "开饭啦", "下次再约"));

	private PhraseCatalog() {
	}

	/** 短句编码是否存在。 */
	public static boolean exists(String code) {
		int[] pos = parse(code);
		return pos != null && pos[1] < GROUPS.get(pos[0]).size();
	}

	/** 按编码取短句正文；不存在返回 null。 */
	public static String text(String code) {
		int[] pos = parse(code);
		if (pos == null || pos[1] >= GROUPS.get(pos[0]).size()) {
			return null;
		}
		return GROUPS.get(pos[0]).get(pos[1]);
	}

	private static int[] parse(String code) {
		if (code == null) {
			return null;
		}
		Matcher m = CODE_PATTERN.matcher(code.trim());
		if (!m.matches()) {
			return null;
		}
		try {
			int group = Integer.parseInt(m.group(1));
			int index = Integer.parseInt(m.group(2));
			if (group < 0 || group >= GROUPS.size()) {
				return null;
			}
			return new int[] { group, index };
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
