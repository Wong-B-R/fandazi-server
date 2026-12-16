-- 只供原集合助手库执行一次。先备份，空库不要重复运行。
ALTER TABLE dish_review DROP INDEX uk_review_context, ADD INDEX idx_review_context(user_id,dish_id,context_key,live_marker);
CREATE TABLE food_image (
  object_key VARCHAR(64) PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  purpose VARCHAR(12) NOT NULL,
  mime VARCHAR(16) NOT NULL,
  content MEDIUMBLOB NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_food_image_owner FOREIGN KEY(owner_id) REFERENCES user(id)
);
