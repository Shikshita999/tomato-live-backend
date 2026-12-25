-- Tomato Live Database Initialization Script (MySQL 8.0)
CREATE DATABASE IF NOT EXISTS tomato_live CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE tomato_live;

CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(64) PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    actor_id VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS customers (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(32),
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    user_id VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS restaurants (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    cuisine VARCHAR(120) DEFAULT 'Multi-Cuisine',
    rating DOUBLE NOT NULL DEFAULT 4.5,
    price_for_two INT NOT NULL DEFAULT 400,
    area_name VARCHAR(120) DEFAULT 'Bengaluru Central',
    image_url VARCHAR(300),
    demo_data BOOLEAN NOT NULL DEFAULT FALSE,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    avg_prep_minutes INT NOT NULL DEFAULT 15,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    user_id VARCHAR(64),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS riders (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'OFFLINE',
    latitude DOUBLE,
    longitude DOUBLE,
    capacity INT NOT NULL DEFAULT 2,
    active_orders_count INT NOT NULL DEFAULT 0,
    last_location_at TIMESTAMP NULL,
    user_id VARCHAR(64),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_riders_status_last_loc (status, last_location_at)
);

CREATE TABLE IF NOT EXISTS orders (
    id VARCHAR(64) PRIMARY KEY,
    customer_id VARCHAR(64) NOT NULL,
    restaurant_id VARCHAR(64) NOT NULL,
    rider_id VARCHAR(64) NULL,
    status VARCHAR(32) NOT NULL,
    payment_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    amount DECIMAL(12, 2) NOT NULL,
    delivery_latitude DOUBLE NOT NULL,
    delivery_longitude DOUBLE NOT NULL,
    items_summary VARCHAR(500),
    estimated_prep_minutes INT NOT NULL DEFAULT 15,
    batch_group_id VARCHAR(64) NULL,
    cancel_reason VARCHAR(255) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accepted_at TIMESTAMP NULL,
    ready_at TIMESTAMP NULL,
    assigned_at TIMESTAMP NULL,
    picked_up_at TIMESTAMP NULL,
    delivered_at TIMESTAMP NULL,
    cancelled_at TIMESTAMP NULL,
    paid_at TIMESTAMP NULL,
    version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_orders_status (status),
    INDEX idx_orders_rider (rider_id),
    INDEX idx_orders_customer (customer_id),
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT fk_orders_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants(id)
);

CREATE TABLE IF NOT EXISTS delivery_offers (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    rider_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_number INT NOT NULL DEFAULT 1,
    distance_km DOUBLE,
    batch_bonus BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    responded_at TIMESTAMP NULL,
    version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_offers_rider_status (rider_id, status),
    INDEX idx_offers_order_status (order_id, status),
    INDEX idx_offers_status_expires (status, expires_at),
    CONSTRAINT fk_offers_order FOREIGN KEY (order_id) REFERENCES orders(id),
    CONSTRAINT fk_offers_rider FOREIGN KEY (rider_id) REFERENCES riders(id)
);

CREATE TABLE IF NOT EXISTS payment_events (
    event_id VARCHAR(128) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    processed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_payment_order (order_id)
);

CREATE TABLE IF NOT EXISTS idempotency_records (
    id VARCHAR(64) PRIMARY KEY,
    idempotency_key VARCHAR(128) NOT NULL,
    endpoint VARCHAR(128) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    response_status INT NOT NULL,
    response_body TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_idempotency_key_endpoint (idempotency_key, endpoint)
);

CREATE TABLE IF NOT EXISTS order_status_history (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32) NOT NULL,
    changed_by VARCHAR(64),
    reason VARCHAR(255),
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_history_order (order_id)
);

CREATE TABLE IF NOT EXISTS menu_items (
    id VARCHAR(64) PRIMARY KEY,
    restaurant_id VARCHAR(64) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(400),
    category VARCHAR(64),
    price DECIMAL(10, 2) NOT NULL,
    rating DOUBLE NOT NULL DEFAULT 4.6,
    veg BOOLEAN NOT NULL DEFAULT TRUE,
    available BOOLEAN NOT NULL DEFAULT TRUE,
    demo_data BOOLEAN NOT NULL DEFAULT FALSE,
    image_url VARCHAR(300),
    INDEX idx_menu_restaurant (restaurant_id),
    CONSTRAINT fk_menu_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants(id)
);
