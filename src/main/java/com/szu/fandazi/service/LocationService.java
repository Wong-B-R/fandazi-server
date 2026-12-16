package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.PartyDtos.PointView;
import com.szu.fandazi.entity.CanteenFacility;
import com.szu.fandazi.entity.PartyLocation;
import com.szu.fandazi.entity.Stall;
import com.szu.fandazi.mapper.CanteenFacilityMapper;
import com.szu.fandazi.mapper.StallMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.Ids;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 位置校验与视图转换。
 * 约定：参照物是「窗口」或「公共设施」二选一；楼层必须与参照物一致且匹配饭局食堂。
 * 标签用英文代码：WINDOW / WALL / AISLE / LONG_TABLE / FOUR_TABLE / SIX_TABLE。
 */
@Service
@RequiredArgsConstructor
public class LocationService {

	private static final Set<String> DIRECTIONS = Set.of("LEFT", "FRONT", "RIGHT", "OPPOSITE");
	private static final Set<String> DISTANCES = Set.of("NEAR", "M5", "M10", "M15", "M20", "UNKNOWN");
	private static final Set<String> TAGS = Set.of("WINDOW", "WALL", "AISLE", "LONG_TABLE", "FOUR_TABLE", "SIX_TABLE");
	private static final Set<String> TABLE_TAGS = Set.of("LONG_TABLE", "FOUR_TABLE", "SIX_TABLE");

	private final StallMapper stallMapper;
	private final CanteenFacilityMapper facilityMapper;

	/** 校验并解析后的位置字段。 */
	public record ResolvedPoint(
			String floorLabel,
			Long stallId,
			Long facilityId,
			String anchorName,
			String directionCode,
			String distanceCode,
			Integer byWindow,
			Integer byWall,
			Integer byAisle,
			String tableKind,
			List<String> tags) {
	}

	/**
	 * 校验位置载荷。
	 *
	 * @param fieldPrefix 错误字段名前缀（发起饭局用 point，位置消息用 location）
	 * @param canteenId   饭局食堂，参照物必须属于该食堂且楼层一致
	 */
	public ResolvedPoint resolve(Long canteenId, String floorLabelRaw, String anchorKindRaw, String anchorIdRaw,
			String directionCodeRaw, String distanceCodeRaw, List<String> tagsRaw, String fieldPrefix) {
		String floorLabel = floorLabelRaw == null ? "" : floorLabelRaw.trim();
		if (floorLabel.isEmpty() || floorLabel.length() > 8) {
			throw BizException.fieldError(fieldPrefix + ".floorLabel", "REQUIRED", "楼层不能为空且最长 8 字");
		}
		String anchorKind = anchorKindRaw == null ? "" : anchorKindRaw.trim().toUpperCase();
		if (!"STALL".equals(anchorKind) && !"FACILITY".equals(anchorKind)) {
			throw BizException.fieldError(fieldPrefix + ".anchorKind", "INVALID_ENUM", "anchorKind 只能是 STALL 或 FACILITY");
		}
		Long anchorId = Ids.parseBody(anchorIdRaw, fieldPrefix + ".anchorId");
		Long stallId = null;
		Long facilityId = null;
		String anchorName;
		if ("STALL".equals(anchorKind)) {
			Stall stall = stallMapper.selectById(anchorId);
			if (stall == null || !Integer.valueOf(1).equals(stall.getEnabled())
					|| !canteenId.equals(stall.getCanteenId())
					|| stall.getFloorLabel() == null || !floorLabel.equals(stall.getFloorLabel().trim())) {
				throw BizException.fieldError(fieldPrefix + ".anchorId", "INVALID_FORMAT", "参照窗口不存在、已停用或不属于该食堂/楼层");
			}
			stallId = stall.getId();
			anchorName = stall.getName();
		} else {
			CanteenFacility facility = facilityMapper.selectById(anchorId);
			if (facility == null || !Integer.valueOf(1).equals(facility.getEnabled())
					|| !canteenId.equals(facility.getCanteenId())
					|| facility.getFloorLabel() == null || !floorLabel.equals(facility.getFloorLabel().trim())) {
				throw BizException.fieldError(fieldPrefix + ".anchorId", "INVALID_FORMAT", "参照设施不存在、已停用或不属于该食堂/楼层");
			}
			facilityId = facility.getId();
			anchorName = facility.getName();
		}

		String directionCode = normalizeCode(directionCodeRaw);
		if (directionCode != null && !DIRECTIONS.contains(directionCode)) {
			throw BizException.fieldError(fieldPrefix + ".directionCode", "INVALID_ENUM", "方向只能是 LEFT/FRONT/RIGHT/OPPOSITE");
		}
		String distanceCode = normalizeCode(distanceCodeRaw);
		if (distanceCode != null && !DISTANCES.contains(distanceCode)) {
			throw BizException.fieldError(fieldPrefix + ".distanceCode", "INVALID_ENUM", "距离只能是 NEAR/M5/M10/M15/M20/UNKNOWN");
		}

		// 标签：去重、只允许白名单、「桌型」最多一个
		List<String> tags = new ArrayList<>();
		int tableCount = 0;
		if (tagsRaw != null) {
			Set<String> seen = new LinkedHashSet<>();
			for (String raw : tagsRaw) {
				if (raw == null) {
					continue;
				}
				String tag = raw.trim().toUpperCase();
				if (!TAGS.contains(tag)) {
					throw BizException.fieldError(fieldPrefix + ".tags", "INVALID_ENUM", "不支持的座位特征：" + raw);
				}
				if (!seen.add(tag)) {
					continue;
				}
				if (TABLE_TAGS.contains(tag)) {
					tableCount++;
				}
				tags.add(tag);
			}
			if (tableCount > 1) {
				throw BizException.fieldError(fieldPrefix + ".tags", "INVALID_ENUM", "桌型特征只能选择一个");
			}
		}
		int byWindow = tags.contains("WINDOW") ? 1 : 0;
		int byWall = tags.contains("WALL") ? 1 : 0;
		int byAisle = tags.contains("AISLE") ? 1 : 0;
		String tableKind = null;
		if (tags.contains("LONG_TABLE")) {
			tableKind = "LONG";
		} else if (tags.contains("FOUR_TABLE")) {
			tableKind = "FOUR";
		} else if (tags.contains("SIX_TABLE")) {
			tableKind = "SIX";
		}
		return new ResolvedPoint(floorLabel, stallId, facilityId, anchorName, directionCode, distanceCode,
				byWindow, byWall, byAisle, tableKind, List.copyOf(tags));
	}

	/** 把校验结果落成一条位置快照（约定点 agreed=true，成员分享 false）。 */
	public PartyLocation toEntity(ResolvedPoint p, Long partyId, Long canteenId, Long authorId, boolean agreed) {
		PartyLocation loc = new PartyLocation();
		loc.setPartyId(partyId);
		loc.setCanteenId(canteenId);
		loc.setAuthorId(authorId);
		loc.setAgreedMarker(agreed ? 1 : null);
		loc.setFloorLabel(p.floorLabel());
		loc.setStallId(p.stallId());
		loc.setFacilityId(p.facilityId());
		loc.setAnchorName(p.anchorName());
		loc.setDirectionCode(p.directionCode());
		loc.setDistanceCode(p.distanceCode());
		loc.setByWindow(p.byWindow());
		loc.setByWall(p.byWall());
		loc.setByAisle(p.byAisle());
		loc.setTableKind(p.tableKind());
		loc.setCreatedAt(Dates.now());
		return loc;
	}

	/** 位置快照 -> 视图（含服务端拼出的中文 label/detail 与英文标签代码）。 */
	public PointView toView(PartyLocation loc) {
		if (loc == null) {
			return null;
		}
		List<String> tags = new ArrayList<>();
		if (Integer.valueOf(1).equals(loc.getByWindow())) {
			tags.add("WINDOW");
		}
		if (Integer.valueOf(1).equals(loc.getByWall())) {
			tags.add("WALL");
		}
		if (Integer.valueOf(1).equals(loc.getByAisle())) {
			tags.add("AISLE");
		}
		if ("LONG".equals(loc.getTableKind())) {
			tags.add("LONG_TABLE");
		} else if ("FOUR".equals(loc.getTableKind())) {
			tags.add("FOUR_TABLE");
		} else if ("SIX".equals(loc.getTableKind())) {
			tags.add("SIX_TABLE");
		}
		boolean stall = loc.getStallId() != null;
		return new PointView(
				String.valueOf(loc.getId()),
				loc.getFloorLabel(),
				stall ? "STALL" : "FACILITY",
				String.valueOf(stall ? loc.getStallId() : loc.getFacilityId()),
				loc.getAnchorName(),
				loc.getDirectionCode(),
				loc.getDistanceCode(),
				tags,
				label(loc),
				detail(tags));
	}

	/** 中文位置描述：楼层 · 参照物 + 方向 + 距离。 */
	public String label(PartyLocation loc) {
		if (loc == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		if (loc.getFloorLabel() != null && !loc.getFloorLabel().isBlank()) {
			sb.append(loc.getFloorLabel()).append(" · ");
		}
		sb.append(loc.getAnchorName() == null ? "" : loc.getAnchorName());
		switch (loc.getDirectionCode() == null ? "" : loc.getDirectionCode()) {
			case "LEFT" -> sb.append("左侧");
			case "FRONT" -> sb.append("正前方");
			case "RIGHT" -> sb.append("右侧");
			case "OPPOSITE" -> sb.append("对面");
			default -> { }
		}
		switch (loc.getDistanceCode() == null ? "" : loc.getDistanceCode()) {
			case "NEAR" -> sb.append("旁边");
			case "M5" -> sb.append("约5 米");
			case "M10" -> sb.append("约10 米");
			case "M15" -> sb.append("约15 米");
			case "M20" -> sb.append("约20 米");
			default -> { }
		}
		return sb.toString();
	}

	/** 中文座位特征描述，前端可直接展示。 */
	public String detail(List<String> tags) {
		if (tags == null || tags.isEmpty()) {
			return "";
		}
		List<String> names = new ArrayList<>();
		for (String tag : tags) {
			names.add(switch (tag) {
				case "WINDOW" -> "靠窗";
				case "WALL" -> "靠墙";
				case "AISLE" -> "靠过道";
				case "LONG_TABLE" -> "长桌";
				case "FOUR_TABLE" -> "四人桌";
				case "SIX_TABLE" -> "六人桌";
				default -> tag;
			});
		}
		return String.join(" · ", names);
	}

	private static String normalizeCode(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		return raw.trim().toUpperCase();
	}
}
