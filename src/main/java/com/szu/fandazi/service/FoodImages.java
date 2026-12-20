package com.szu.fandazi.service;
import com.szu.fandazi.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import javax.imageio.ImageIO;
import java.io.*;
import java.util.*;

@Service
@RequiredArgsConstructor
public class FoodImages {
    private final JdbcTemplate db;
    private final PermissionService permissions;
    public record Image(String mime, byte[] content) {}

    public String upload(long uid, String purpose, byte[] bytes) {
        if (!Set.of("CARD","REVIEW","COVER").contains(purpose)) throw new BizException("图片用途不正确");
        if (purpose.equals("COVER")) permissions.requireAdmin(uid);
        else if (purpose.equals("REVIEW")) permissions.requireEligible(uid);
        else if (!Integer.valueOf(1).equals(permissions.requireUser(uid).getStatus()))
            throw BizException.forbidden("账号不可用");
        if (bytes.length == 0 || bytes.length > 2097152) throw new BizException("图片大小需在2MB以内");
        String mime;
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new BizException("请选择 JPG 或 PNG");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                mime = "image/" + reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("image/png","image/jpeg").contains(mime) ||
                    (long)reader.getWidth(0)*reader.getHeight(0)>16000000)
                    throw new BizException("需要 JPG 或 PNG，最多1600万像素");
                reader.read(0);
            } finally { reader.dispose(); }
        } catch (IOException | IllegalArgumentException e) { throw new BizException("无法读取图片"); }
        String key = UUID.randomUUID().toString();
        db.update("INSERT INTO food_image(object_key,owner_id,purpose,mime,content) VALUES(?,?,?,?,?)",
            key,uid,purpose,mime,bytes);
        return key;
    }

    public void checkOwner(long uid, String purpose, String key) {
        if (db.queryForObject("SELECT COUNT(*) FROM food_image WHERE owner_id=? AND purpose=? AND object_key=?",
            Integer.class,uid,purpose,key)!=1) throw new BizException("请先上传本人对应用途的图片");
    }

    public Image get(long uid, String key) {
        var user = permissions.requireUser(uid);
        if (!Integer.valueOf(1).equals(user.getStatus())) throw BizException.forbidden("账号不可用");
        var found=db.query("""
            SELECT mime,content FROM food_image i WHERE object_key=? AND
            (owner_id=? OR ?=1 OR purpose='COVER' OR (purpose='REVIEW' AND EXISTS (
              SELECT 1 FROM dish_review_image ri JOIN dish_review r ON r.id=ri.review_id AND ri.review_revision=r.revision
              JOIN dish d ON d.id=r.dish_id JOIN stall s ON s.id=d.stall_id JOIN canteen c ON c.id=s.canteen_id
              WHERE s.enabled=1 AND c.enabled=1 AND ri.object_key=i.object_key AND d.enabled=1
              AND r.audit_status='APPROVED' AND ri.media_audit_status='APPROVED' AND r.deleted_at IS NULL)))
            """,(rs,n)->new Image(rs.getString(1),rs.getBytes(2)),key,uid,"ADMIN".equals(user.getRole())?1:0);
        if (found.isEmpty()) throw BizException.notFound("图片不存在或不可见");
        return found.get(0);
    }
}
