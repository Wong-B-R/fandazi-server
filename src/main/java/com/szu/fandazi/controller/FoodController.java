package com.szu.fandazi.controller;

import com.szu.fandazi.common.*;
import com.szu.fandazi.mapper.*;
import com.szu.fandazi.service.*;
import com.szu.fandazi.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.security.MessageDigest;

@RestController
@RequestMapping("/api/food")
@RequiredArgsConstructor
public class FoodController {
    private final JdbcTemplate db;
    private final FoodImages images;
    private final UserMapper users;
    private final PartyMapper parties;
    private final UserPartyRecordMapper members;
    private final PermissionService permissions;
    private final JwtUtil jwt;
    private final AuditLog audit;
    private final NotificationService notices;
    @Value("${food.admin.password:}") private String password;
    @Value("${food.admin.username:admin}") private String username;
    @Value("${food.admin.id:5}") private long adminId;

    record Login(String username,String password) {}
    @PostMapping("/admin/login")
    public Result<?> login(@RequestBody Login input) {
        if (password.isBlank() || !username.equals(input.username()) || !password.equals(input.password()))
            throw BizException.unauthorized("未配置管理账号或账号密码错误");
        permissions.requireAdmin(adminId);
        return Result.ok(Map.of("token",jwt.createToken(adminId)));
    }

    @PostMapping("/images")
    public Result<?> upload(@RequestParam("purpose") String purpose, @RequestParam("file") MultipartFile file)
            throws java.io.IOException {
        return Result.ok(Map.of("objectKey",images.upload(UserContext.require(),purpose,file.getBytes())));
    }

    @GetMapping("/images/{key}")
    public ResponseEntity<byte[]> picture(@PathVariable String key) {
        var image=images.get(UserContext.require(),key);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(image.mime()))
                .header("X-Content-Type-Options","nosniff").body(image.content());
    }

    record Review(String requestId, Long dishId, Long partyId, int stars, String text, List<String> photos) {}
    @Transactional
    @PostMapping("/review")
    public Result<?> review(@RequestBody Review input) throws Exception {
        long uid = UserContext.require();
        users.selectForUpdate(uid);
        permissions.requireEligible(uid);
        String text=input.text()==null?"":input.text().strip();
        var photos=input.photos()==null?List.<String>of():input.photos();
        if (input.dishId()==null || input.stars()<1 || input.stars()>5 || text.isBlank()
                || text.codePointCount(0,text.length())>200 || photos.size()>3)
            throw new BizException("请选择菜品和1至5星，填写1至200字评价，最多3张图");
        if(input.requestId()==null || !input.requestId().matches("[A-Za-z0-9_-]{1,64}"))
            throw new BizException("请提供1至64位请求编号");
        byte[] request=input.requestId().getBytes(StandardCharsets.UTF_8);
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(new com.fasterxml.jackson.databind.ObjectMapper()
            .writeValueAsBytes(Arrays.asList(input.dishId(),input.partyId(),input.stars(),text,photos)));
        var prior=db.query("SELECT review_id,payload_hash FROM dish_review_request WHERE user_id=? AND request_id=?",
            (rs,n)->{
                if (!Arrays.equals(rs.getBytes(2),hash)) throw BizException.conflict("REQUEST_CONFLICT","请求编号已用于另一条评价");
                return rs.getString(1);
            },uid,request);
        if(!prior.isEmpty()) return Result.ok(Map.of("reviewId",prior.get(0)));
        if(db.queryForObject("""
            SELECT COUNT(*) FROM dish d JOIN stall s ON d.stall_id=s.id JOIN canteen c ON c.id=s.canteen_id
            WHERE d.id=? AND d.enabled=1 AND s.enabled=1 AND c.enabled=1
            """,Integer.class,input.dishId())==0) throw BizException.notFound("菜品不可用");
        if(input.partyId()!=null) {
            var party=parties.selectById(input.partyId());
            var member=members.selectByUserParty(uid,input.partyId());
            if(party==null || member==null || member.getLeftAt()!=null || !"FINISHED".equals(PartyLifecycle.status(party,Dates.now())))
                throw BizException.forbidden("仅结束饭局的参与者可提交本次用餐评价");
        }
        photos.forEach(key -> images.checkOwner(uid,"REVIEW",key));
        var generated=new GeneratedKeyHolder();
        db.update(conn -> {
            var stmt=conn.prepareStatement("""
                INSERT INTO dish_review(user_id,dish_id,party_id,origin,context_key,rating,comment)
                VALUES(?,?,?,?,?,?,?)
                """,new String[]{"id"});
            stmt.setLong(1,uid);
            stmt.setLong(2,input.dishId());
            stmt.setObject(3,input.partyId());
            stmt.setString(4,input.partyId()==null?"DIRECT":"PARTY");
            stmt.setLong(5,input.partyId()==null?0L:input.partyId());
            stmt.setInt(6,input.stars());
            stmt.setString(7,text);
            return stmt;
        },generated);
        long id=Objects.requireNonNull(generated.getKey()).longValue();
        for(int i=0;i<photos.size();i++) db.update("""
            INSERT INTO dish_review_image(review_id,review_revision,position,object_key) VALUES(?,1,?,?)
            """,id,i+1,photos.get(i));
        db.update("INSERT INTO dish_review_request(user_id,request_id,review_id,review_revision,payload_hash) VALUES(?,?,?,1,?)",
            uid,request,id,hash);
        return Result.ok(Map.of("reviewId",Long.toString(id)));
    }

    private List<Map<String,Object>> reviews(boolean admin, boolean personal, String condition,String order,Object... args) {
        var rows=db.queryForList("""
            SELECT r.id,r.dish_id,r.user_id,r.rating AS stars,r.comment AS content,lower(r.audit_status) AS state,
                   u.nickname,d.name,r.created_at,r.party_id,r.revision,r.reviewed_at,r.reviewed_by,r.audit_trace_id
            FROM dish_review r JOIN user u ON u.id=r.user_id JOIN dish d ON d.id=r.dish_id
            JOIN stall s ON s.id=d.stall_id JOIN canteen c ON c.id=s.canteen_id
            WHERE r.deleted_at IS NULL AND
            """ + condition+" ORDER BY "+order+" r.created_at DESC,r.id DESC",args);
        for(var row:rows) {
            byte[] trace=(byte[])row.remove("audit_trace_id");
            if (admin) {
                row.put("version",trace==null?"":Base64.getEncoder().encodeToString(trace));
                row.put("history",audit.history("review",row.get("id")));
            } else {
                row.remove("reviewed_at");
                row.remove("reviewed_by");
            }
            if ((personal||admin) && "rejected".equals(row.get("state")))
                row.put("reason",audit.rejection("review",row.get("id")));
            row.put("mine",String.valueOf(UserContext.require()).equals(String.valueOf(row.remove("user_id"))));
            row.put("photos",db.queryForList("SELECT object_key FROM dish_review_image WHERE review_id=? AND review_revision=? ORDER BY position",
                    String.class,row.get("id"),row.get("revision")));
            asStrings(row,"id","dish_id","party_id");
        }
        return rows;
    }

    private static void asStrings(Map<String,Object> row,String... keys) {
        for(String key:keys) if(row.get(key)!=null) row.put(key,row.get(key).toString());
    }

    @GetMapping("/reviews/mine")
    public Result<?> mine() { return Result.ok(reviews(false,true,"r.user_id=?","",UserContext.require())); }

    @GetMapping("/dishes/{id}")
    public Result<?> dish(@PathVariable long id,@RequestParam(defaultValue="newest") String sort) {
        if(!Set.of("newest","rating").contains(sort)) throw new BizException("无效排序");
        var dish=dishes(false).stream().filter(d->Long.toString(id).equals(d.get("id"))).findFirst()
            .orElseThrow(()->BizException.notFound("菜品不可用"));
        dish.put("reviews", reviews(false,false,"r.dish_id=? AND r.audit_status='APPROVED' AND d.enabled=1 AND s.enabled=1 AND c.enabled=1",
            "rating".equals(sort)?"r.rating DESC,":"",id));
        return Result.ok(dish);
    }

    private List<Map<String,Object>> dishes(boolean manage) {
        var rows=db.queryForList("""
            SELECT d.id,d.name,d.stall_id,d.enabled,d.cover_image_key AS photo,s.canteen_id,
              (SELECT COUNT(*) FROM dish_review WHERE dish_id=d.id AND deleted_at IS NULL AND audit_status='APPROVED') AS review_count,
              (SELECT ROUND(AVG(rating),1) FROM dish_review WHERE dish_id=d.id AND deleted_at IS NULL AND audit_status='APPROVED') AS rating
            FROM dish d JOIN stall s ON s.id=d.stall_id JOIN canteen c ON c.id=s.canteen_id
            WHERE 1=1
            """ + (manage?"":" AND s.enabled=1 AND c.enabled=1 AND d.enabled=1")+" ORDER BY d.id");
        rows.forEach(r->asStrings(r,"id","stall_id","canteen_id"));
        return rows;
    }

    @GetMapping("/menu")
    public Result<?> menu(){ return catalog(false); }

    @GetMapping("/admin")
    public Result<?> dashboard(){
        permissions.requireAdmin(UserContext.require());
        return catalog(true);
    }

    private Result<?> catalog(boolean admin){
        var data=new HashMap<String,Object>();
        if(admin){
            var cards=db.queryForList("""
                SELECT v.id,u.nickname,v.school_name,v.document_type AS card_kind,v.document_object_key AS card_photo,
                       lower(v.status) AS state,v.submitted_at AS created_at,v.reviewed_at,v.reviewed_by
                FROM campus_verification_request v JOIN user u ON v.user_id=u.id
                ORDER BY v.submitted_at DESC,v.id DESC
                """);
            cards.forEach(r->{
                asStrings(r,"id");
                r.put("history",audit.history("cert",r.get("id")));
            });
            data.put("operator",permissions.requireAdmin(UserContext.require()).getNickname());
            data.put("cards",cards);
            data.put("reviews",reviews(true,false,"1=1",""));
        }
        var halls=db.queryForList("SELECT id,name,location,enabled,cover_image_key AS cover FROM canteen WHERE "+(admin?"1=1":"enabled=1")+" ORDER BY id");
        var windows=db.queryForList("""
            SELECT s.id,s.name,s.canteen_id,s.floor_label,s.enabled FROM stall s JOIN canteen c ON c.id=s.canteen_id
            WHERE
            """+(admin?"1=1":"s.enabled=1 AND c.enabled=1")+" ORDER BY s.id");
        var facilities=db.queryForList("""
            SELECT s.id,s.name,s.canteen_id,s.floor_label,s.enabled FROM canteen_facility s JOIN canteen c ON c.id=s.canteen_id
            WHERE
            """+(admin?"1=1":"s.enabled=1 AND c.enabled=1")+" ORDER BY s.id");
        facilities.forEach(r->asStrings(r,"id","canteen_id"));
        data.put("facilities",facilities);
        halls.forEach(r->asStrings(r,"id"));
        windows.forEach(r->asStrings(r,"id","canteen_id"));
        data.put("halls",halls);
        data.put("windows",windows);
        data.put("dishes",dishes(admin));
        return Result.ok(data);
    }

    record Decision(String state,String reason,String version) {}
    @Transactional
    @PostMapping("/admin/review/{id}")
    public Result<Void> decide(@PathVariable long id,@RequestBody Decision decision){
        long uid=UserContext.require();
        permissions.requireAdmin(uid);
        String next=Objects.toString(decision.state(),"").toUpperCase(Locale.ROOT);
        String from=switch(next) {
            case "REJECTED","APPROVED" -> "PENDING";
            case "HIDDEN" -> "APPROVED";
            case "RESTORED" -> "HIDDEN";
            default -> throw new BizException("无效操作");
        };
        String result=switch(next) {
            case "REJECTED" -> "已驳回";
            case "HIDDEN" -> "已隐藏";
            case "RESTORED" -> "已恢复显示";
            default -> "已通过";
        };
        String trace=UUID.randomUUID().toString();
        String body=next.equals("REJECTED") ? AuditLog.reason(decision.reason()) : "你的菜品评价"+result;
        String event="review:"+id+":"+next+":"+trace;
        if(next.equals("RESTORED")) next="APPROVED";
        var rows=db.queryForList("SELECT user_id,audit_trace_id FROM dish_review WHERE id=? AND deleted_at IS NULL FOR UPDATE",id);
        if(rows.isEmpty()) throw BizException.notFound("评价不存在");
        byte[] last=(byte[])rows.get(0).get("audit_trace_id");
        String version=last==null?"":Base64.getEncoder().encodeToString(last);
        if((decision.version()!=null && !version.equals(decision.version())) || db.update("""
            UPDATE dish_review SET audit_status=?,reviewed_by=?,reviewed_at=?,audit_trace_id=?
            WHERE id=? AND audit_status=? AND deleted_at IS NULL
            """,next,uid,Dates.now(),trace.getBytes(StandardCharsets.UTF_8),id,from)!=1)
            throw BizException.conflict("REVIEW_CHANGED","评价状态已变化，请刷新");
        notices.notify(((Number)rows.get(0).get("user_id")).longValue(),uid,null,null,
                "REVIEW_RESULT",event,"菜品评价"+result,body,Dates.now());
        db.update("""
            UPDATE dish_review_image SET media_audit_status=? WHERE review_id=?
            AND review_revision=(SELECT revision FROM dish_review WHERE id=?)
            """,next,id,id);
        return Result.ok();
    }

    record Edit(String name,Long stall,Boolean enabled,String photo) {}
    @Transactional
    @PostMapping("/edit/{type}/{id}")
    public Result<Void> edit(@PathVariable String type,@PathVariable long id,@RequestBody Edit e){
        long uid=UserContext.require();
        permissions.requireAdmin(uid);
        if(e.photo()!=null) images.checkOwner(uid,"COVER",e.photo());
        if("hall".equals(type)){
            if(e.photo()==null) throw new BizException("请选择封面图片");
            if(db.update("UPDATE canteen SET cover_image_key=?,cover_updated_by=?,cover_updated_at=CURRENT_TIMESTAMP WHERE id=?",
                e.photo(),uid,id)==0) throw BizException.notFound("食堂不存在");
        } else if("dish".equals(type)){
            String name=Objects.toString(e.name(),"").strip();
            if(name.isBlank() || name.codePointCount(0,name.length())>32 || e.enabled()==null || e.stall()==null)
                throw new BizException("请检查菜名、窗口及上架状态");
            if(db.update("""
                UPDATE dish SET name=?,stall_id=?,enabled=?,cover_image_key=COALESCE(?,cover_image_key)
                WHERE id=? AND EXISTS(SELECT 1 FROM stall s JOIN canteen c ON c.id=s.canteen_id WHERE s.id=? AND s.enabled=1 AND c.enabled=1)
                """,name,e.stall(),e.enabled()?1:0,e.photo(),id,e.stall())==0) throw BizException.notFound("菜品或窗口不可用");
        } else throw new BizException("无效操作");
        return Result.ok();
    }
}
