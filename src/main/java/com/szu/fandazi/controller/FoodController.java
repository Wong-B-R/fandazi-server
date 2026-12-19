package com.szu.fandazi.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.common.*;
import com.szu.fandazi.service.FoodFiles;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.PropertySource;

@RestController
@RequestMapping("/api/food")
@PropertySource(value="file:.local/admin.properties", ignoreResourceNotFound=true)
public class FoodController {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    private final FoodFiles files;
    private final HttpServletRequest request;
    private final String username;
    private final String password;

    public FoodController(JdbcTemplate db, ObjectMapper json, FoodFiles files,
                          HttpServletRequest request,
                          @Value("${food.admin.username:admin}") String username,
                          @Value("${food.admin.password:}") String password) {
        this.db = db;
        this.json = json;
        this.files = files;
        this.request = request;
        this.username = username;
        this.password = password;
    }

    record Login(String username, String password) {}

    @PostMapping("/admin/login")
    public Result<Void> login(@RequestBody Login input) {
        if (password.isBlank() || !username.equals(input.username()) || !password.equals(input.password()))
            throw BizException.unauthorized("账号或密码错误");
        var session = request.getSession();
        request.changeSessionId();
        session.setAttribute("foodAdmin",true);
        return Result.ok();
    }

    @PostMapping("/admin/logout")
    public Result<Void> logout() {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        return Result.ok();
    }

    private void admin() {
        var session = request.getSession(false);
        if (session == null || !Boolean.TRUE.equals(session.getAttribute("foodAdmin")))
            throw BizException.forbidden("请先登录管理端");
    }

    private static String image(String value) {
        if (value == null || value.length() > 3000000 ||
                !(value.startsWith("data:image/jpeg;base64,") || value.startsWith("data:image/png;base64,")))
            throw new BizException("请使用较小的 JPG 或 PNG 图片");
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(
                Base64.getDecoder().decode(value.substring(value.indexOf(',')+1))))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new BizException("图片损坏或格式错误");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                if (!reader.getFormatName().equalsIgnoreCase(value.startsWith("data:image/png") ? "png" : "jpeg")
                        || (long)reader.getWidth(0)*reader.getHeight(0)>16000000)
                    throw new BizException("图片格式不符或尺寸过大");
                reader.read(0);
            } finally { reader.dispose(); }
        } catch (IOException | IllegalArgumentException e) {
            throw new BizException("图片损坏或格式错误");
        }
        return value;
    }

    @GetMapping("/campus")
    public Result<Integer> campus() {
        return Result.ok(db.queryForObject("SELECT verify_status FROM user WHERE id=?", Integer.class, UserContext.get()));
    }

    @GetMapping("/campus/result")
    public Result<?> campusResult() {
        int status = campus().getData();
        String reason = status==3 ? files.read().campusReasons.getOrDefault(UserContext.get(),"") : "";
        return Result.ok(Map.of("status",status,"reason",reason));
    }

    @Transactional
    @PostMapping("/campus")
    public Result<Void> submit(@RequestBody FoodFiles.Card card) {
        long uid = UserContext.get();
        if (!"校园卡".equals(card.kind()) && !"学生证".equals(card.kind())) throw new BizException("请选择校园卡或学生证");
        image(card.photo());
        if (db.update("UPDATE user SET verify_status=1,verified=0 WHERE id=?",uid)==0)
            throw BizException.notFound("用户不存在");
        files.update(data -> {
            data.campusReasons.remove(uid);
            data.cards.put(uid,card);
        });
        return Result.ok();
    }

    private static long positiveId(JsonNode node) {
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue()<1)
            throw new BizException("编号必须为正整数");
        return node.longValue();
    }

    private static String required(String text, int limit, String field) {
        String clean = text==null ? "" : text.strip();
        if (clean.codePoints().allMatch(Character::isSpaceChar) || clean.codePointCount(0,clean.length())>limit)
            throw new BizException(field+"须为 1 至 "+limit+" 字");
        return clean;
    }

    record Review(long dishId, int stars, String text, List<String> photos) {}
    @PostMapping("/review")
    public Result<Void> postReview(@RequestBody JsonNode body) throws IOException {
        positiveId(body.path("dishId"));
        if (!body.path("stars").isIntegralNumber() || !body.path("stars").canConvertToInt())
            throw new BizException("评分必须是 1 至 5 的整数");
        if (!body.path("photos").isArray() || !body.path("text").isTextual())
            throw new BizException("请检查评价内容和图片列表");
        for (JsonNode photo : body.get("photos")) {
            if (!photo.isTextual()) throw new BizException("评价图片格式错误");
        }
        return review(json.treeToValue(body,Review.class));
    }

    Result<Void> review(Review r) throws IOException {
        String content = required(r.text(),200,"评价内容");
        if (db.queryForObject("SELECT COUNT(*) FROM user WHERE id=? AND verified=1 AND verify_status=2 AND status=1",
                Integer.class,UserContext.get())==0) throw BizException.forbidden("请先完成校园认证");
        if (r.stars()<1 || r.stars()>5 || r.photos().size()>3) throw new BizException("请检查评分和图片数量");
        r.photos().forEach(FoodController::image);
        if (db.queryForObject("SELECT COUNT(*) FROM dish d JOIN stall s ON d.stall_id=s.id JOIN canteen c ON c.id=s.canteen_id WHERE d.id=? AND c.enabled=1",Integer.class,r.dishId())==0)
            throw BizException.notFound("菜品不存在");
        String photos = json.writeValueAsString(r.photos());
        files.update(data -> {
            if (data.offline.contains(r.dishId())) throw new BizException("菜品已下架");
            long id = data.reviews.isEmpty() ? 1 : data.reviews.get(0).id()+1;
            data.reviews.add(0,new FoodFiles.Review(id,UserContext.get(),r.dishId(),r.stars(),
                    content,photos,Instant.now().getEpochSecond(),"pending",null));
        });
        return Result.ok();
    }

    @GetMapping("/menu")
    public Result<?> menu() { return list(false,false); }

    @GetMapping("/my-reviews")
    public Result<?> myReviews() { return list(false,true); }

    @GetMapping("/admin")
    public Result<?> dashboard() {
        admin();
        return list(true,false);
    }

    private Result<?> list(boolean manage, boolean personal) {
        var data = new HashMap<String,Object>();
        var local = files.read();
        if (manage) {
            var cards = db.queryForList("SELECT id,nickname FROM user WHERE verify_status=1");
            cards.removeIf(row -> !local.cards.containsKey(id(row)));
            cards.forEach(row -> {
                var card = local.cards.get(id(row));
                row.put("card_kind",card.kind());
                row.put("card_photo",card.photo());
            });
            data.put("cards",cards);
        }
        var halls = db.queryForList("SELECT id,name FROM canteen WHERE enabled=1");
        halls.forEach(row -> row.put("cover",local.covers.get(id(row))));
        data.put("halls",halls);
        data.put("windows",db.queryForList("SELECT s.id,s.name,s.canteen_id FROM stall s JOIN canteen c ON c.id=s.canteen_id WHERE c.enabled=1"));
        var dishes = db.queryForList("SELECT d.id,d.name,d.stall_id FROM dish d JOIN stall s ON s.id=d.stall_id JOIN canteen c ON c.id=s.canteen_id WHERE c.enabled=1");
        if (!manage && !personal) dishes.removeIf(row -> local.offline.contains(id(row)));
        Map<Long,Object> names = new HashMap<>();
        for (var row : dishes) {
            long id = id(row);
            names.put(id,row.get("name"));
            row.put("photo",local.photos.get(id));
            row.put("enabled",local.offline.contains(id) ? 0 : 1);
        }
        data.put("dishes",dishes);
        var reviews = new ArrayList<Map<String,Object>>();
        var authors = new HashMap<Long,String>();
        for (var r : local.reviews) {
            boolean mine = Objects.equals(UserContext.get(),r.userId());
            if (!names.containsKey(r.dishId())) continue;
            if (personal && !mine) continue;
            if (!manage && !personal && !"approved".equals(r.state())) continue;
            String author = authors.computeIfAbsent(r.userId(),uid ->
                    db.queryForObject("SELECT COALESCE(MAX(nickname),'同学') FROM user WHERE id=?",String.class,uid));
            var row = new HashMap<String,Object>(Map.of("id",r.id(),"dish_id",r.dishId(),"stars",r.stars(),"content",r.content(),
                    "photos",r.photos(),"state",r.state(),"nickname",author,"name",names.get(r.dishId()),
                    "created",r.created(),"mine",mine));
            if ((manage || personal) && r.reason()!=null) row.put("reason",r.reason());
            reviews.add(row);
        }
        data.put("reviews",reviews);
        return Result.ok(data);
    }

    private static long id(Map<String,Object> row) { return ((Number)row.get("id")).longValue(); }

    record Decision(String state, String reason) {}
    @Transactional
    @PostMapping("/admin/{type}/{id}")
    public Result<Void> decide(@PathVariable String type,@PathVariable long id,@RequestBody Decision input) {
        admin();
        String reason = "rejected".equals(input.state()) ? required(input.reason(),200,"驳回理由") : null;
        boolean pass = "approved".equals(input.state());
        boolean card = type.equals("campus");
        if (!pass && !"rejected".equals(input.state()) && !(type.equals("review") && "hidden".equals(input.state())))
            throw new BizException("无效操作");
        if (card) {
            if (db.update("UPDATE user SET verify_status=?,verified=? WHERE id=? AND verify_status=1",pass?2:3,pass?1:0,id)==0)
                throw new BizException("没有待审核的申请");
            files.update(data -> {
                if (pass) data.campusReasons.remove(id);
                else data.campusReasons.put(id,reason);
                if (data.cards.remove(id)==null) throw new BizException("没有待审核的证件");
            });
        } else if (type.equals("review")) {
            files.update(data -> {
                for (int i=0;i<data.reviews.size();i++) {
                    var review = data.reviews.get(i);
                    if (review.id()!=id) continue;
                    String expected = "hidden".equals(input.state()) ? "approved" : "pending";
                    if (!expected.equals(review.state())) throw new BizException("评价状态已变化，请刷新后再操作");
                    data.reviews.set(i,review.withState(input.state(),reason));
                    return;
                }
                throw BizException.notFound("评价不存在");
            });
        } else throw new BizException("无效操作");
        return Result.ok();
    }

    record Edit(String name, long stall, boolean enabled, String photo) {}
    @Transactional
    @PostMapping("/edit/{type}/{id}")
    public Result<Void> postEdit(@PathVariable String type,@PathVariable long id,@RequestBody JsonNode body) {
        admin();
        if (body.hasNonNull("photo") && !body.get("photo").isTextual()) throw new BizException("图片格式错误");
        String photo = body.path("photo").asText(null);
        if ("dish".equals(type)) {
            if (!body.path("enabled").isBoolean()) throw new BizException("请选择上下架状态");
            if (!body.path("name").isTextual()) throw new BizException("请填写菜名");
            return edit(type,id,new Edit(body.get("name").textValue(),positiveId(body.path("stall")),body.get("enabled").booleanValue(),photo));
        }
        return edit(type,id,new Edit(null,0,false,photo));
    }

    Result<Void> edit(String type,long id,Edit e) {
        admin();
        if (type.equals("hall")) {
            if (db.queryForObject("SELECT COUNT(*) FROM canteen WHERE id=? AND enabled=1",Integer.class,id)==0)
                throw BizException.notFound("食堂不存在或已停用");
            files.update(data -> data.covers.put(id,image(e.photo())));
        } else if (type.equals("dish")) {
            String name = required(e.name(),32,"菜名");
            if (e.photo()!=null) image(e.photo());
            if (db.update("UPDATE dish SET name=?,stall_id=? WHERE id=? AND EXISTS (SELECT 1 FROM stall s JOIN canteen c ON c.id=s.canteen_id WHERE s.id=? AND c.enabled=1)",
                    name,e.stall(),id,e.stall())==0) throw new BizException("菜品或窗口不存在");
            files.update(data -> {
                if (e.enabled()) data.offline.remove(id);
                else data.offline.add(id);
                if (e.photo()!=null) data.photos.put(id,e.photo());
            });
        } else throw new BizException("无效操作");
        return Result.ok();
    }
}
