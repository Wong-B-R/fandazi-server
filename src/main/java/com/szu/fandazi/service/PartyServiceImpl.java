package com.szu.fandazi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.szu.fandazi.common.ApiException;
import com.szu.fandazi.dto.CreatePartyRequest;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.entity.UserProfile;
import com.szu.fandazi.mapper.CanteenMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.mapper.UserProfileMapper;
import com.szu.fandazi.mapper.UserTasteMapper;
import com.szu.fandazi.vo.PartyCancelResult;
import com.szu.fandazi.vo.PartyCreatedResult;
import com.szu.fandazi.vo.PartyMemberView;
import com.szu.fandazi.vo.PartyOwnerView;
import com.szu.fandazi.vo.PartyQuitResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@Service
public class PartyServiceImpl implements PartyService {

    @Autowired
    private PartyMapper partyMapper;
    @Autowired
    private UserPartyRecordMapper userPartyRecordMapper;
    @Autowired
    private UserProfileMapper userProfileMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private CanteenMapper canteenMapper;
    @Autowired
    private UserTasteMapper userTasteMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // 饭局状态：1 报名中 2 已满员 3 已取消 4 已结束
    private static final int STATUS_RECRUITING = 1;
    private static final int STATUS_FULL = 2;
    private static final int STATUS_CANCELLED = 3;
    private static final int STATUS_FINISHED = 4;

    // 迟退判定窗口：开餐前 60 分钟内退出算迟到
    private static final long LATE_EXIT_WINDOW_MINUTES = 60L;

    // 业务时区
    private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final ZoneOffset OFFSET_SHANGHAI = ZoneOffset.ofHours(8);

    // canteenId 必须是 BIGINT 十进制字符串
    private static final Pattern BIGINT_ID_PATTERN = Pattern.compile("^[1-9][0-9]{0,18}$");

    private static final int MIN_CAPACITY = 2;
    private static final int MAX_CAPACITY = 6;
    private static final int MAX_STALL_NAME_LENGTH = 32;
    private static final int MAX_REMARK_LENGTH = 255;

    // ================== 发起饭局 ==================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PartyCreatedResult createParty(Long userId, CreatePartyRequest request) {
        if (userId == null) {
            throw new ApiException(401, "UNAUTHORIZED", "未登录");
        }
        if (request == null) {
            throw new ApiException(400, "VALIDATION_FAILED", "请求体不能为空");
        }

        // 1. 发起人资格：资料完善 + 认证通过 + 账号正常
        User owner = checkOwnerQualified(userId);

        // 2. 字段校验：一次性收集所有字段错误再返回，不逐条抛
        List<Map<String, String>> errors = new ArrayList<>();

        LocalDateTime mealTime = null;
        if (isBlank(request.getMealTime())) {
            errors.add(fieldError("mealTime", "REQUIRED"));
        } else {
            mealTime = parseMealTime(request.getMealTime());
            if (mealTime == null) {
                errors.add(fieldError("mealTime", "INVALID_FORMAT"));
            } else if (!mealTime.isAfter(LocalDateTime.now(ZONE_SHANGHAI))) {
                errors.add(fieldError("mealTime", "NOT_FUTURE"));
            }
        }

        Long canteenId = null;
        if (isBlank(request.getCanteenId())) {
            errors.add(fieldError("canteenId", "REQUIRED"));
        } else if (!BIGINT_ID_PATTERN.matcher(request.getCanteenId().trim()).matches()) {
            errors.add(fieldError("canteenId", "INVALID_FORMAT"));
        } else {
            canteenId = Long.valueOf(request.getCanteenId().trim());
        }

        Integer capacity = request.getCapacity();
        if (capacity == null) {
            errors.add(fieldError("capacity", "REQUIRED"));
        } else if (capacity < MIN_CAPACITY || capacity > MAX_CAPACITY) {
            errors.add(fieldError("capacity", "OUT_OF_RANGE"));
        }

        Integer payType = null;
        if (isBlank(request.getPaymentMethod())) {
            errors.add(fieldError("paymentMethod", "REQUIRED"));
        } else {
            payType = parsePaymentMethod(request.getPaymentMethod());
            if (payType == null) {
                errors.add(fieldError("paymentMethod", "INVALID_ENUM"));
            }
        }

        // 窗口名：不传 / null / 纯空白 → null
        String stallName = null;
        if (!isBlank(request.getStallName())) {
            stallName = request.getStallName().trim();
            if (countCodePoints(stallName) > MAX_STALL_NAME_LENGTH) {
                errors.add(fieldError("stallName", "TOO_LONG"));
            }
        }

        // 备注：不传 / null → 空串
        String remark = request.getRemark() == null ? "" : request.getRemark();
        if (countCodePoints(remark) > MAX_REMARK_LENGTH) {
            errors.add(fieldError("remark", "TOO_LONG"));
        }

        if (!errors.isEmpty()) {
            throw new ApiException(400, "VALIDATION_FAILED", "参数校验失败", Map.of("errors", errors));
        }

        // 3. 食堂必须存在且启用
        Canteen canteen = canteenMapper.selectById(canteenId);
        if (canteen == null || !Integer.valueOf(1).equals(canteen.getEnabled())) {
            throw new ApiException(404, "CANTEEN_NOT_FOUND", "食堂不存在或已停用");
        }

        // 4. 同一个事务里写两张表：饭局 + 发起人的参与记录
        LocalDateTime now = LocalDateTime.now(ZONE_SHANGHAI);

        Party party = new Party();
        party.setOwnerId(userId);
        party.setMealTime(mealTime);
        party.setCanteenId(canteenId);
        party.setWindowName(stallName);
        party.setMaxCount(capacity);
        party.setCurrentCount(1);
        party.setMemberIds(String.valueOf(userId));
        party.setPayType(payType);
        party.setRemark(remark);
        party.setStatus(STATUS_RECRUITING);
        partyMapper.insert(party);

        UserPartyRecord record = new UserPartyRecord();
        record.setUserId(userId);
        record.setPartyId(party.getId());
        record.setJoinedAt(now);
        record.setLeftAt(null);
        userPartyRecordMapper.insert(record);

        log.info("发起饭局成功 userId={} partyId={} mealTime={} capacity={}",
                userId, party.getId(), mealTime, capacity);

        // 5. 组装返回
        List<String> tasteTags = userTasteMapper.selectTagsByUserId(userId);

        PartyOwnerView ownerView = new PartyOwnerView();
        ownerView.setUserId(String.valueOf(userId));
        ownerView.setNickname(owner.getNickname());
        ownerView.setTasteTags(tasteTags);

        PartyMemberView memberView = new PartyMemberView();
        memberView.setUserId(String.valueOf(userId));
        memberView.setNickname(owner.getNickname());
        memberView.setRole("OWNER");
        memberView.setTasteTags(tasteTags);

        PartyCreatedResult result = new PartyCreatedResult();
        result.setPartyId(String.valueOf(party.getId()));
        result.setStatus(convertStatus(party.getStatus()));
        result.setMemberCount(1);
        result.setCapacity(capacity);
        result.setMealTime(formatMealTime(mealTime));
        result.setCanteenId(String.valueOf(canteenId));
        result.setCanteenName(canteen.getName());
        result.setStallName(stallName);
        result.setPaymentMethod(paymentMethodName(payType));
        result.setRemark(remark);
        result.setOwner(ownerView);
        result.setMembers(List.of(memberView));
        return result;
    }

    /**
     * 发起人资格：昵称/学院/年级非空，且校园身份审核通过、账号正常
     */
    private User checkOwnerQualified(Long userId) {
        User user = userMapper.selectAccountById(userId);
        if (user == null) {
            throw new ApiException(403, "PERMISSION_DENIED", "用户不存在，请先登录");
        }
        if (isBlank(user.getNickname()) || isBlank(user.getCollege()) || isBlank(user.getGrade())) {
            throw new ApiException(403, "PERMISSION_DENIED", "请先完善昵称、学院、年级再发起饭局");
        }
        // 库里 verified=1 视为校园认证已通过（对应契约的 verifyStatus=APPROVED）
        if (!Integer.valueOf(1).equals(user.getVerified())) {
            throw new ApiException(403, "PERMISSION_DENIED", "校园身份未通过审核，暂时不能发起饭局");
        }
        // 账号状态：本周库还没有 status 列，视为 NORMAL，不拦
        return user;
    }

    /**
     * 解析 mealTime：支持带偏移的 ISO 8601（转成东八区本地时间）和不带偏移的本地时间
     */
    private LocalDateTime parseMealTime(String text) {
        String value = text.trim();
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZONE_SHANGHAI).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            // 继续尝试不带偏移的格式
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            // 继续尝试 yyyy-MM-dd HH:mm(:ss)
        }
        for (String pattern : new String[]{"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm"}) {
            try {
                return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern));
            } catch (DateTimeParseException ignored) {
                // 换下一种格式
            }
        }
        return null;
    }

    /**
     * paymentMethod 枚举转 party.pay_type：AA=1 SEPARATE=2 OWNER_PAY=3
     */
    private Integer parsePaymentMethod(String paymentMethod) {
        switch (paymentMethod.trim().toUpperCase()) {
            case "AA": return 1;
            case "SEPARATE": return 2;
            case "OWNER_PAY": return 3;
            default: return null;
        }
    }

    private String paymentMethodName(Integer payType) {
        if (payType == null) {
            return null;
        }
        switch (payType) {
            case 1: return "AA";
            case 2: return "SEPARATE";
            case 3: return "OWNER_PAY";
            default: return null;
        }
    }

    /**
     * 统一输出 ISO 8601 + 东八区偏移，例如 2026-11-30T12:00:00+08:00
     */
    private String formatMealTime(LocalDateTime mealTime) {
        return OffsetDateTime.of(mealTime, OFFSET_SHANGHAI).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private Map<String, String> fieldError(String field, String reason) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("field", field);
        error.put("reason", reason);
        return error;
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private int countCodePoints(String text) {
        return text.codePointCount(0, text.length());
    }

    // ================== 退出饭局 ==================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PartyQuitResult quitParty(Long userId, Long partyId) {
        if (userId == null) {
            throw new ApiException(401, "UNAUTHORIZED", "未登录");
        }

        // 1. 悲观锁锁定饭局行，避免并发退出/取消把人数改乱
        Party party = partyMapper.selectByIdForUpdate(partyId);
        if (party == null) {
            throw new ApiException(404, "PARTY_NOT_FOUND", "饭局不存在或已被删除");
        }
        log.info("退出饭局 userId={} partyId={} ownerId={} status={}",
                userId, partyId, party.getOwnerId(), party.getStatus());

        // 2. 饭局状态校验：已取消 / 已结束都算状态冲突，HTTP 409
        if (Integer.valueOf(STATUS_CANCELLED).equals(party.getStatus())) {
            throw new ApiException(409, "PARTY_CANCELLED", "饭局已取消，无法退出");
        }
        if (Integer.valueOf(STATUS_FINISHED).equals(party.getStatus()) || isMealTimePassed(party)) {
            throw new ApiException(409, "PARTY_FINISHED", "饭局已结束，无法退出");
        }

        // 3. 身份校验：发起人不能退出，应该走取消接口 → HTTP 403
        if (party.getOwnerId() != null && party.getOwnerId().equals(userId)) {
            throw new ApiException(403, "PERMISSION_DENIED", "发起人不能退出饭局，请使用取消接口");
        }

        // 4. 校验有效参与记录（left_at 为空才算还在局里），不在局里 → HTTP 409
        UserPartyRecord record = userPartyRecordMapper.selectValidRecord(userId, partyId);
        if (record == null) {
            throw new ApiException(409, "NOT_MEMBER", "你未加入该饭局，无法退出");
        }

        // 5. 更新饭局：成员串移除自己，人数减一
        List<Long> memberIdList = parseMemberIds(party.getMemberIds());
        memberIdList.removeIf(id -> id.equals(userId));
        party.setMemberIds(joinMemberIds(memberIdList));

        int currentCount = party.getCurrentCount() == null ? memberIdList.size() + 1 : party.getCurrentCount();
        int newCount = Math.max(currentCount - 1, 0);
        party.setCurrentCount(newCount);

        // 满员状态下有人退出，回到报名中
        if (Integer.valueOf(STATUS_FULL).equals(party.getStatus())
                && party.getMaxCount() != null && newCount < party.getMaxCount()) {
            party.setStatus(STATUS_RECRUITING);
        }
        partyMapper.updateById(party);

        // 6. 参与记录写入退出时间
        record.setLeftAt(LocalDateTime.now(ZONE_SHANGHAI));
        userPartyRecordMapper.updateById(record);

        // 7. 迟退判定：距开餐 0~60 分钟之间退出，记一次违规
        if (isLateExit(party)) {
            addLateExitViolation(userId, partyId);
        }

        // 8. 组装返回
        PartyQuitResult result = new PartyQuitResult();
        result.setPartyId(String.valueOf(partyId));
        result.setStatus(convertStatus(party.getStatus()));
        result.setMemberCount(newCount);
        return result;
    }

    // ================== 取消饭局 ==================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PartyCancelResult cancelParty(Long userId, Long partyId) {
        if (userId == null) {
            throw new ApiException(401, "UNAUTHORIZED", "未登录");
        }

        // 1. 悲观锁锁定饭局行
        Party party = partyMapper.selectByIdForUpdate(partyId);
        if (party == null) {
            throw new ApiException(404, "PARTY_NOT_FOUND", "饭局不存在或已被删除");
        }
        log.info("取消饭局 userId={} partyId={} ownerId={} status={}",
                userId, partyId, party.getOwnerId(), party.getStatus());

        // 2. 状态校验：已取消 / 已结束都算状态冲突，HTTP 409
        if (Integer.valueOf(STATUS_CANCELLED).equals(party.getStatus())) {
            throw new ApiException(409, "PARTY_CANCELLED", "饭局已取消，请勿重复操作");
        }
        if (Integer.valueOf(STATUS_FINISHED).equals(party.getStatus()) || isMealTimePassed(party)) {
            throw new ApiException(409, "PARTY_FINISHED", "饭局已结束，无法取消");
        }

        // 3. 身份校验：只有发起人能取消 → HTTP 403
        if (party.getOwnerId() == null || !party.getOwnerId().equals(userId)) {
            throw new ApiException(403, "PERMISSION_DENIED", "仅饭局发起人可以取消饭局");
        }

        // 4. 改状态和取消时间；成员串、人数保持原样（取消 ≠ 退出，不扣人数）
        party.setStatus(STATUS_CANCELLED);
        party.setCancelledAt(LocalDateTime.now(ZONE_SHANGHAI));
        partyMapper.updateById(party);

        // 5. 把还挂着的参与记录统一打上退出时间，避免已取消饭局残留在"进行中"列表里
        int closed = userPartyRecordMapper.closeActiveRecords(partyId, party.getCancelledAt());
        log.info("取消饭局 partyId={} 关闭参与记录 {} 条", partyId, closed);

        // 6. 组装返回
        PartyCancelResult result = new PartyCancelResult();
        result.setPartyId(String.valueOf(partyId));
        result.setStatus("CANCELLED");
        result.setMemberCount(party.getCurrentCount());
        return result;
    }

    // ================== 内部工具 ==================

    /**
     * 追加一条迟退违规记录，同一个人同一个饭局只记一次
     */
    private void addLateExitViolation(Long userId, Long partyId) {
        UserProfile profile = userProfileMapper.selectByIdForUpdate(userId);
        if (profile == null) {
            log.warn("用户 {} 没有 user_profile 记录，跳过违规记录", userId);
            return;
        }

        ArrayNode recordsArray = readViolationArray(profile.getViolationRecords());

        for (JsonNode node : recordsArray) {
            if ("LATE_EXIT".equals(node.path("event_type").asText())
                    && node.path("party_id").asLong() == partyId) {
                log.info("用户 {} 饭局 {} 已有迟退记录，不重复写入", userId, partyId);
                return;
            }
        }

        ObjectNode newRecord = objectMapper.createObjectNode();
        newRecord.put("event_key", "LATE_EXIT:" + partyId);
        newRecord.put("party_id", partyId);
        newRecord.put("event_type", "LATE_EXIT");
        newRecord.put("occurred_at", LocalDateTime.now(ZONE_SHANGHAI).toString());
        newRecord.put("credit_change", 0);
        newRecord.putNull("credit_applied_at");
        recordsArray.add(newRecord);

        try {
            profile.setViolationRecords(objectMapper.writeValueAsString(recordsArray));
        } catch (JsonProcessingException e) {
            throw new ApiException(500, "SYSTEM_ERROR", "违规记录处理失败");
        }
        userProfileMapper.updateById(profile);
        log.info("用户 {} 饭局 {} 写入迟退违规记录", userId, partyId);
    }

    /**
     * 把数据库里的 violation_records 文本读成 JSON 数组，坏数据直接重置成空数组
     */
    private ArrayNode readViolationArray(String recordsJson) {
        if (recordsJson == null || recordsJson.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            JsonNode node = objectMapper.readTree(recordsJson);
            if (node instanceof ArrayNode arrayNode) {
                return arrayNode;
            }
        } catch (JsonProcessingException e) {
            log.warn("violation_records 不是合法 JSON，重置为空数组");
        }
        return objectMapper.createArrayNode();
    }

    /**
     * member_ids 是 "2,1" 这种逗号串，解析时顺便去掉空格和空值
     */
    private List<Long> parseMemberIds(String memberIds) {
        List<Long> list = new ArrayList<>();
        if (memberIds == null || memberIds.isBlank()) {
            return list;
        }
        for (String part : memberIds.split(",")) {
            String id = part.trim();
            if (id.isEmpty()) {
                continue;
            }
            try {
                list.add(Long.parseLong(id));
            } catch (NumberFormatException e) {
                log.warn("member_ids 里有非法值: {}", id);
            }
        }
        return list;
    }

    private String joinMemberIds(List<Long> memberIdList) {
        StringBuilder sb = new StringBuilder();
        for (Long id : memberIdList) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    /**
     * 开餐时间是否已经过了
     */
    private boolean isMealTimePassed(Party party) {
        return party.getMealTime() != null && LocalDateTime.now(ZONE_SHANGHAI).isAfter(party.getMealTime());
    }

    /**
     * 迟退：距离开餐还有 0~60 分钟
     */
    private boolean isLateExit(Party party) {
        if (party.getMealTime() == null) {
            return false;
        }
        long minutesUntilMeal = Duration.between(LocalDateTime.now(ZONE_SHANGHAI), party.getMealTime()).toMinutes();
        return minutesUntilMeal > 0 && minutesUntilMeal < LATE_EXIT_WINDOW_MINUTES;
    }

    /**
     * 状态码转枚举字符串
     */
    private String convertStatus(Integer status) {
        if (status == null) {
            return "UNKNOWN";
        }
        switch (status) {
            case STATUS_RECRUITING: return "RECRUITING";
            case STATUS_FULL: return "FULL";
            case STATUS_CANCELLED: return "CANCELLED";
            case STATUS_FINISHED: return "FINISHED";
            default: return "UNKNOWN";
        }
    }
}
