package com.szu.fandazi.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.common.*;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.service.SpinService;
import com.szu.fandazi.service.FoodFiles;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FoodControllerTest {
    private final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:food;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER"));
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp;
    private final String photo = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

    @AfterEach void cleanup() { UserContext.clear(); }

    @Test void moderation() throws Exception {
        String path = temp.resolve("food.json").toString();
        var mapper = new ObjectMapper();
        var files = new FoodFiles(mapper,path);
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        var api = new FoodController(db,mapper,files,request,"admin","test-pass");
        db.execute("CREATE TABLE user(id bigint,nickname varchar,status int,verify_status int,verified int)");
        db.execute("INSERT INTO user VALUES(1,'管理',1,2,1),(2,'同学',1,0,0)");
        db.execute("CREATE TABLE canteen(id bigint,name varchar,enabled int)");
        db.execute("INSERT INTO canteen VALUES(1,'食堂',1)");
        db.execute("CREATE TABLE stall(id bigint,name varchar,canteen_id bigint)");
        db.execute("INSERT INTO stall VALUES(1,'窗口',1)");
        db.execute("CREATE TABLE dish(id bigint,name varchar,stall_id bigint,is_signature int)");
        db.execute("INSERT INTO dish VALUES(1,'饭',1,1)");
        db.execute("CREATE TABLE spin_log(user_id bigint,created_at datetime)");
        UserContext.set(2L);
        assertThrows(BizException.class,api::dashboard);
        assertThrows(BizException.class,()->api.decide("campus",2,new FoodController.Decision("approved",null)));
        assertThrows(BizException.class,()->api.login(new FoodController.Login("admin","wrong")));
        api.submit(new FoodFiles.Card("校园卡",photo));
        assertEquals(1,api.campus().getData());
        UserContext.clear();
        api.login(new FoodController.Login("admin","test-pass"));
        assertTrue(api.dashboard().getData().toString().contains(photo));
        api.decide("campus",2,new FoodController.Decision("approved",null));
        UserContext.set(2L);
        api.logout();
        assertThrows(BizException.class,api::dashboard);
        assertEquals(2,api.campus().getData());
        api.review(new FoodController.Review(1,5,"好吃",List.of(photo)));
        assertFalse(api.menu().getData().toString().contains("好吃"));
        UserContext.clear();
        api.login(new FoodController.Login("admin","test-pass"));
        api.decide("review",1,new FoodController.Decision("approved",null));
        assertTrue(api.menu().getData().toString().contains("好吃"));
        api.decide("review",1,new FoodController.Decision("hidden",null));
        assertFalse(api.menu().getData().toString().contains("好吃"));
        api.edit("hall",1,new FoodController.Edit(null,0,false,photo));
        assertTrue(api.menu().getData().toString().contains(photo));
        api.edit("dish",1,new FoodController.Edit("炒饭",1,false,photo));
        assertFalse(api.menu().getData().toString().contains("炒饭"));
        var restored = new FoodFiles(mapper,path).read();
        assertTrue(restored.offline.contains(1L));
        assertEquals(photo,restored.photos.get(1L));
        assertEquals(photo,restored.covers.get(1L));
        assertTrue(restored.cards.isEmpty());
        assertEquals("hidden",restored.reviews.get(0).state());
        var users=mock(UserMapper.class);
        when(users.selectForUpdate(2L)).thenReturn(new com.szu.fandazi.entity.User());
        var spin=new SpinService(users,db,files);
        assertEquals(ErrorCode.SPIN_NO_CANDIDATE,assertThrows(BizException.class,()->spin.spin(2L,null)).getCode());
        api.edit("dish",1,new FoodController.Edit("炒饭",1,true,null));
        assertTrue(api.menu().getData().toString().contains("炒饭"));
    }
}
