-- ICU гарантирует работу lower() для кириллицы даже при системной локали C.
ALTER TABLE users ALTER COLUMN full_name TYPE varchar(120) COLLATE "und-x-icu";
ALTER TABLE categories
    ALTER COLUMN name TYPE varchar(100) COLLATE "und-x-icu",
    ALTER COLUMN description TYPE varchar(600) COLLATE "und-x-icu";
ALTER TABLE services
    ALTER COLUMN name TYPE varchar(120) COLLATE "und-x-icu",
    ALTER COLUMN description TYPE varchar(1000) COLLATE "und-x-icu";
ALTER TABLE order_items ALTER COLUMN service_name TYPE varchar(120) COLLATE "und-x-icu";
