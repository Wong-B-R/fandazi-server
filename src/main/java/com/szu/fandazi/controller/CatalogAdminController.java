package com.szu.fandazi.controller;

import com.szu.fandazi.common.*;
import com.szu.fandazi.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.Objects;

@RestController
@RequestMapping("/api/admin/catalog")
@RequiredArgsConstructor
public class CatalogAdminController {
    private final JdbcTemplate db;
    private final PermissionService permissions;
    private final FoodImages images;

    record Item(String name,String location,Long hall,String floor,Long stall,Boolean enabled,String photo) {}

    private String field(String raw,int limit,String label) {
        String value=Objects.toString(raw,"").strip();
        if(value.isBlank() || value.codePointCount(0,value.length())>limit)
            throw new BizException(label+"需填写 1 至 "+limit+" 字");
        return value;
    }

    @Transactional
    @PostMapping("/{kind}/{key}")
    public Result<Void> save(@PathVariable String kind,@PathVariable String key,@RequestBody Item item) {
        long uid=UserContext.require();
        permissions.requireAdmin(uid);
        String table=switch(kind) {
            case "halls" -> "canteen";
            case "windows" -> "stall";
            case "facilities" -> "canteen_facility";
            case "dishes" -> "dish";
            default -> throw new BizException("未知类型");
        };
        boolean add="new".equals(key);
        long id=0;
        if(!add) {
            try { id=Long.parseLong(key); } catch(NumberFormatException e) {throw new BizException("编号错误");}
            if(db.queryForList("SELECT id FROM "+table+" WHERE id=? FOR UPDATE",id).isEmpty())
                throw BizException.notFound("记录不存在");
        }
        if(item.enabled()==null) throw new BizException("请选择状态");
        int enabled=item.enabled()?1:0;
        String name=field(item.name(),kind.equals("facilities")?40:32,"名称");
        if(item.photo()!=null) images.checkOwner(uid,"COVER",item.photo());
        try {
            // 旧食堂和窗口的主键不是自增列，锁定最大编号分配新编号。
            if(add && (table.equals("canteen") || table.equals("stall"))) {
                var ids=db.queryForList("SELECT id FROM "+table+" ORDER BY id DESC LIMIT 1 FOR UPDATE",Long.class);
                id=ids.isEmpty()?1:ids.get(0)+1;
            }
            if(table.equals("canteen")) {
                String location=Objects.toString(item.location(),"").strip();
                if(location.codePointCount(0,location.length())>64) throw new BizException("位置最多 64 字");
                if(add) db.update("INSERT INTO canteen(id,name,location,enabled) VALUES(?,?,?,?)",id,name,location,enabled);
                else db.update("UPDATE canteen SET name=?,location=?,enabled=? WHERE id=?",name,location,enabled,id);
                if(item.photo()!=null) db.update("UPDATE canteen SET cover_image_key=?,cover_updated_at=CURRENT_TIMESTAMP,cover_updated_by=? WHERE id=?",item.photo(),uid,id);
            } else if(table.equals("dish")) {
                if((add || item.enabled() || !Objects.equals(item.stall(),db.queryForObject("SELECT stall_id FROM dish WHERE id=?",Long.class,id)))
                    && db.queryForObject("SELECT COUNT(*) FROM stall s JOIN canteen c ON c.id=s.canteen_id WHERE s.id=? AND s.enabled=1 AND c.enabled=1",Integer.class,item.stall())!=1)
                    throw new BizException("请选择有效且启用的窗口");
                if(add) db.update("INSERT INTO dish(name,stall_id,enabled,cover_image_key) VALUES(?,?,?,?)",name,item.stall(),enabled,item.photo());
                else db.update("UPDATE dish SET name=?,stall_id=?,enabled=?,cover_image_key=COALESCE(?,cover_image_key) WHERE id=?",name,item.stall(),enabled,item.photo(),id);
            } else {
                if((add || item.enabled() || !Objects.equals(item.hall(),db.queryForObject("SELECT canteen_id FROM "+table+" WHERE id=?",Long.class,id)))
                    && db.queryForObject("SELECT COUNT(*) FROM canteen WHERE id=? AND enabled=1",Integer.class,item.hall())!=1)
                    throw new BizException("请选择启用的食堂");
                String floor=field(item.floor(),8,"楼层");
                if(!add) db.update("UPDATE "+table+" SET name=?,canteen_id=?,floor_label=?,enabled=? WHERE id=?",name,item.hall(),floor,enabled,id);
                else if(table.equals("stall")) db.update("INSERT INTO stall(id,name,canteen_id,floor_label,enabled) VALUES(?,?,?,?,?)",id,name,item.hall(),floor,enabled);
                else db.update("INSERT INTO canteen_facility(name,canteen_id,floor_label,enabled) VALUES(?,?,?,?)",name,item.hall(),floor,enabled);
            }
        } catch(DataIntegrityViolationException e) {
            throw new BizException("名称重复或地点已被饭局引用，请保留原食堂、楼层并另建地点");
        }
        return Result.ok();
    }
}
