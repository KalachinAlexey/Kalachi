CREATE TYPE order_status AS ENUM ('CREATED', 'ISSUED', 'CANCELLED');
CREATE TYPE loyalty_tier AS ENUM ('BRONZE', 'SILVER', 'GOLD');
CREATE TYPE reason AS ENUM ('NEW_FRIEND', 'FRIEND_ORDER', 'ORDER', 'REDEMPTION', 'CANCELLATION_REFUND');
CREATE TYPE menu_item_type AS ENUM ('DRINK', 'ADDON');
CREATE TYPE coffee_size AS ENUM ('SMALL', 'MEDIUM', 'LARGE', 'ADDON');

CREATE TABLE stores (
    id uuid PRIMARY KEY,
    address varchar NOT NULL
);
CREATE TABLE menu_items (
    id uuid PRIMARY KEY,
    name varchar NOT NULL,
    type menu_item_type NOT NULL,
    is_available boolean NOT NULL,
    description varchar NOT NULL DEFAULT '',
    CONSTRAINT menu_items_name_length CHECK (char_length(name) <= 100),
    CONSTRAINT menu_items_description_length CHECK (char_length(description) <= 300)
);
CREATE TABLE menu_variants (
    id uuid PRIMARY KEY,
    menu_item_id uuid NOT NULL REFERENCES menu_items,
    size coffee_size NOT NULL,
    price bigint NOT NULL,
    is_available boolean NOT NULL DEFAULT true,
    is_current boolean NOT NULL DEFAULT true,
    CHECK (is_current OR NOT is_available)
);
CREATE UNIQUE INDEX menu_variants_current_size ON menu_variants (menu_item_id, size) WHERE is_current;

CREATE TABLE customers (
    id uuid PRIMARY KEY,
    phone varchar NOT NULL UNIQUE,
    display_name varchar NOT NULL,
    loyalty_tier loyalty_tier NOT NULL,
    is_active boolean NOT NULL,
    favorite_id uuid REFERENCES menu_items,
    created_at timestamptz NOT NULL,
    CONSTRAINT customers_display_name_length CHECK (char_length(display_name) <= 80)
);

CREATE TABLE orders (
    id uuid PRIMARY KEY,
    customer_id uuid REFERENCES customers,
    store_id uuid NOT NULL REFERENCES stores,
    total_amount bigint NOT NULL CHECK (total_amount >= 0),
    created_at timestamptz NOT NULL,
    closed_at timestamptz,
    status order_status NOT NULL,
    CHECK ((closed_at IS NOT NULL) = (status IN ('ISSUED', 'CANCELLED')))
);

CREATE INDEX orders_store_date ON orders (store_id, created_at DESC);
CREATE INDEX orders_customer_status ON orders (customer_id, status, closed_at DESC);

CREATE TABLE order_items (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES orders,
    menu_variant_id uuid NOT NULL REFERENCES menu_variants,
    quantity integer NOT NULL CHECK (quantity > 0),
    reward boolean NOT NULL
);

CREATE INDEX order_items_order ON order_items (order_id);

CREATE TABLE bonus_transactions (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES customers,
    order_id uuid NOT NULL REFERENCES orders,
    points_delta integer NOT NULL CHECK (points_delta <> 0),
    reason reason NOT NULL,
    created_at timestamptz NOT NULL,
    UNIQUE (order_id, customer_id, reason)
);

CREATE INDEX bonus_transactions_customer_date ON bonus_transactions (customer_id, created_at DESC);

CREATE TABLE login_challenges (
    phone varchar PRIMARY KEY,
    verifier varchar NOT NULL,
    session_key varchar NOT NULL,
    expires_at timestamptz NOT NULL,
    used boolean NOT NULL
);
