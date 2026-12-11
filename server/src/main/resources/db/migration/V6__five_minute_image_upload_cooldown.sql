CREATE TABLE image_upload_cooldowns
(
    user_id       UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    cooldown_until TIMESTAMP WITH TIME ZONE NOT NULL
);
