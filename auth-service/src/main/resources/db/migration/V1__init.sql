CREATE TABLE role (
  id   INT PRIMARY KEY,
  name VARCHAR(20) NOT NULL UNIQUE
);
INSERT INTO role (id, name) VALUES (1, 'USER'), (2, 'ADMIN');

CREATE TABLE app_user (
  id            UUID PRIMARY KEY,
  username      VARCHAR(50)  NOT NULL UNIQUE,
  email         VARCHAR(120) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at    TIMESTAMP    NOT NULL
);

CREATE TABLE user_role (
  user_id UUID NOT NULL REFERENCES app_user (id),
  role_id INT  NOT NULL REFERENCES role (id),
  PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_token (
  id         UUID PRIMARY KEY,
  user_id    UUID        NOT NULL REFERENCES app_user (id),
  token_hash VARCHAR(64) NOT NULL UNIQUE,
  expires_at TIMESTAMP   NOT NULL,
  revoked    BOOLEAN     NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_refresh_user ON refresh_token (user_id);
