-- V1: Baseline schema for EV Rent Platform (PostgreSQL + PostGIS)
CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE IF NOT EXISTS profiles (
    id UUID PRIMARY KEY,
    role VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    phone VARCHAR(255) UNIQUE,
    email VARCHAR(255) UNIQUE,
    password_hash VARCHAR(255),
    auth_provider VARCHAR(255),
    provider_id VARCHAR(255),
    email_verified BOOLEAN NOT NULL,
    avatar_url VARCHAR(1000),
    cccd_number VARCHAR(255),
    cccd_issued_date DATE,
    cccd_issued_place VARCHAR(255),
    license_number VARCHAR(255),
    license_class VARCHAR(255),
    license_issued_date DATE,
    tax_code VARCHAR(255),
    company_name VARCHAR(255),
    is_verified BOOLEAN NOT NULL,
    cccd_front_path VARCHAR(255),
    cccd_back_path VARCHAR(255),
    license_front_path VARCHAR(255),
    license_back_path VARCHAR(255),
    bank_name VARCHAR(255),
    bank_account_number VARCHAR(255),
    bank_account_owner VARCHAR(255),
    gender VARCHAR(255),
    bio TEXT,
    social_links TEXT,
    trip_completed_count INTEGER,
    trip_cancel_count INTEGER,
    banned BOOLEAN NOT NULL,
    ban_reason VARCHAR(255),
    banned_at TIMESTAMP(6),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS user_providers (
    id UUID PRIMARY KEY,
    profile_id UUID NOT NULL,
    provider VARCHAR(20) NOT NULL,
    provider_id VARCHAR(255),
    created_at TIMESTAMP(6),
    CONSTRAINT uq_user_providers_provider_id UNIQUE (provider, provider_id)
);

CREATE TABLE IF NOT EXISTS vehicles (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES profiles(id),
    brand VARCHAR(255) NOT NULL,
    model VARCHAR(255) NOT NULL,
    vehicle_type VARCHAR(255),
    year INTEGER,
    seats INTEGER,
    frame_number VARCHAR(255) NOT NULL,
    engine_number VARCHAR(255) NOT NULL,
    plate_number VARCHAR(255) NOT NULL,
    battery_capacity DOUBLE PRECISION,
    range_km INTEGER,
    daily_rate BIGINT NOT NULL,
    hourly_rate BIGINT NOT NULL,
    status VARCHAR(255) NOT NULL,
    condition_notes TEXT,
    description TEXT,
    pickup_address VARCHAR(255),
    image_url TEXT,
    current_lat DOUBLE PRECISION,
    current_lng DOUBLE PRECISION,
    home_lat DOUBLE PRECISION,
    home_lng DOUBLE PRECISION,
    location geometry(Point, 4326),
    current_location_updated_at TIMESTAMP(6),
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS vehicle_images (
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    image_url TEXT
);

CREATE TABLE IF NOT EXISTS rentals (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES profiles(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    owner_id UUID NOT NULL REFERENCES profiles(id),
    start_time TIMESTAMP(6) NOT NULL,
    end_time TIMESTAMP(6) NOT NULL,
    actual_return_time TIMESTAMP(6),
    pickup_location VARCHAR(255),
    return_location VARCHAR(255),
    total_amount BIGINT NOT NULL,
    deposit_amount BIGINT NOT NULL,
    late_fee BIGINT,
    coupon_code VARCHAR(255),
    discount_amount BIGINT,
    status VARCHAR(255) NOT NULL,
    notes TEXT,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS rental_tracking (
    id UUID PRIMARY KEY,
    rental_id UUID NOT NULL,
    vehicle_id UUID NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    speed_kmh DOUBLE PRECISION,
    battery_percent INTEGER,
    recorded_at TIMESTAMP(6) NOT NULL
);

CREATE TABLE IF NOT EXISTS payments (
    id UUID PRIMARY KEY,
    rental_id UUID NOT NULL,
    user_id UUID NOT NULL,
    amount BIGINT NOT NULL,
    method VARCHAR(255) NOT NULL,
    payment_type VARCHAR(255) NOT NULL,
    qr_content TEXT,
    qr_image_url TEXT,
    transaction_id VARCHAR(255),
    reference_code VARCHAR(255) UNIQUE,
    transfer_content VARCHAR(255),
    status VARCHAR(255) NOT NULL,
    paid_at TIMESTAMP(6),
    created_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS coupons (
    id UUID PRIMARY KEY,
    code VARCHAR(255) NOT NULL UNIQUE,
    description VARCHAR(255),
    discount_type VARCHAR(255) NOT NULL,
    discount_value DOUBLE PRECISION NOT NULL,
    min_amount BIGINT,
    max_discount BIGINT,
    max_uses INTEGER,
    used_count INTEGER,
    valid_from TIMESTAMP(6),
    valid_until TIMESTAMP(6),
    is_active BOOLEAN NOT NULL,
    created_by UUID,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS reviews (
    id UUID PRIMARY KEY,
    rental_id UUID NOT NULL UNIQUE,
    user_id UUID NOT NULL,
    vehicle_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    rating INTEGER NOT NULL,
    comment TEXT,
    created_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS review_images (
    review_id UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    image_url VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS reports (
    id UUID PRIMARY KEY,
    reporter_id UUID NOT NULL REFERENCES profiles(id),
    reported_user_id UUID NOT NULL REFERENCES profiles(id),
    rental_id UUID,
    reason VARCHAR(255) NOT NULL,
    description TEXT,
    status VARCHAR(255) NOT NULL,
    admin_notes TEXT,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES profiles(id),
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(255),
    reference_id VARCHAR(255),
    is_read BOOLEAN NOT NULL,
    created_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS commission_invoices (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES profiles(id),
    month INTEGER NOT NULL,
    year INTEGER NOT NULL,
    total_revenue BIGINT NOT NULL,
    commission_rate DOUBLE PRECISION NOT NULL,
    commission_amount BIGINT NOT NULL,
    order_code BIGINT UNIQUE,
    payos_checkout_url VARCHAR(1000),
    payos_qr_code VARCHAR(1000),
    status VARCHAR(255) NOT NULL,
    notification_sent_at TIMESTAMP(6),
    paid_at TIMESTAMP(6),
    created_at TIMESTAMP(6),
    CONSTRAINT uq_commission_owner_period UNIQUE (owner_id, month, year)
);

CREATE TABLE IF NOT EXISTS trip_posts (
    id UUID PRIMARY KEY,
    author_id UUID NOT NULL REFERENCES profiles(id),
    post_type VARCHAR(255) NOT NULL,
    origin_name VARCHAR(255) NOT NULL,
    origin_address VARCHAR(255),
    origin_lat DOUBLE PRECISION,
    origin_lng DOUBLE PRECISION,
    destination_name VARCHAR(255) NOT NULL,
    destination_address VARCHAR(255),
    destination_lat DOUBLE PRECISION,
    destination_lng DOUBLE PRECISION,
    waypoints TEXT,
    route_string TEXT,
    departure_time TIMESTAMP(6) NOT NULL,
    vehicle_type VARCHAR(255),
    vehicle_description VARCHAR(255),
    total_seats INTEGER NOT NULL,
    available_seats INTEGER NOT NULL,
    estimated_cost BIGINT,
    cost_note VARCHAR(255),
    luggage_allowance VARCHAR(255),
    gender_preference VARCHAR(255),
    driver_gender VARCHAR(255),
    ride_rules TEXT,
    description TEXT,
    status VARCHAR(255) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_bookings (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES trip_posts(id),
    passenger_id UUID NOT NULL REFERENCES profiles(id),
    agreed_price BIGINT,
    custom_pickup VARCHAR(255),
    custom_pickup_lat DOUBLE PRECISION,
    custom_pickup_lng DOUBLE PRECISION,
    custom_dropoff VARCHAR(255),
    custom_dropoff_lat DOUBLE PRECISION,
    custom_dropoff_lng DOUBLE PRECISION,
    seats_booked INTEGER NOT NULL,
    note TEXT,
    status VARCHAR(255) NOT NULL,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_conversations (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES trip_posts(id),
    participant1_id UUID NOT NULL REFERENCES profiles(id),
    participant2_id UUID NOT NULL REFERENCES profiles(id),
    booking_id UUID,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6),
    CONSTRAINT uq_trip_conversations UNIQUE (post_id, participant1_id, participant2_id)
);

CREATE TABLE IF NOT EXISTS trip_messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES trip_conversations(id),
    sender_id UUID NOT NULL REFERENCES profiles(id),
    message_type VARCHAR(255) NOT NULL,
    content TEXT,
    media_url VARCHAR(1000),
    media_thumbnail_url VARCHAR(1000),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    booking_id UUID,
    sent_at TIMESTAMP(6),
    is_read BOOLEAN NOT NULL,
    is_deleted BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_comments (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES trip_posts(id),
    user_id UUID NOT NULL REFERENCES profiles(id),
    content TEXT NOT NULL,
    created_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_location_shares (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES trip_bookings(id),
    share_token VARCHAR(255) NOT NULL UNIQUE,
    driver_name VARCHAR(255),
    driver_phone VARCHAR(255),
    vehicle_plate VARCHAR(255),
    is_active BOOLEAN NOT NULL,
    expires_at TIMESTAMP(6),
    created_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_location_logs (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL,
    user_id UUID NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    recorded_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_reports (
    id UUID PRIMARY KEY,
    reporter_id UUID NOT NULL REFERENCES profiles(id),
    reported_user_id UUID REFERENCES profiles(id),
    reported_post_id UUID,
    reason VARCHAR(255) NOT NULL,
    description TEXT,
    evidence_urls TEXT,
    status VARCHAR(255) NOT NULL,
    admin_notes TEXT,
    created_at TIMESTAMP(6),
    updated_at TIMESTAMP(6)
);

CREATE TABLE IF NOT EXISTS trip_reviews (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES trip_bookings(id),
    reviewer_id UUID NOT NULL REFERENCES profiles(id),
    reviewee_id UUID NOT NULL REFERENCES profiles(id),
    rating INTEGER NOT NULL,
    tags TEXT,
    comment TEXT,
    created_at TIMESTAMP(6),
    CONSTRAINT uq_trip_reviews UNIQUE (booking_id, reviewer_id)
);
