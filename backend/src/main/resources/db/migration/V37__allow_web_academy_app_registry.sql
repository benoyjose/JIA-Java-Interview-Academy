ALTER TABLE academy_apps DROP CONSTRAINT chk_academy_app_platform;
ALTER TABLE academy_apps
    ADD CONSTRAINT chk_academy_app_platform CHECK (platform IN ('ANDROID','IOS','WEB'));
