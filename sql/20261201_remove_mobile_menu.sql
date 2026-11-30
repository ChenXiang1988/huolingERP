-- 一次性脚本：已有库下线「移动作业」菜单（2026-12-01）
-- 新库由 init.sql 直接初始化，无需执行；本脚本只对已部署库执行一次。
-- 执行后让在线用户重新登录，菜单缓存随之刷新。

BEGIN;

-- 先删角色授权，再删菜单，避免外键报错
DELETE FROM sys_role_menu
 WHERE menu_id IN (
   SELECT id FROM sys_menu
    WHERE id IN (15, 330, 331, 333) OR path = '/m' OR path LIKE '/m/%'
 );

DELETE FROM sys_menu WHERE id IN (330, 331, 333);
DELETE FROM sys_menu WHERE id = 15;

COMMIT;

-- 校验：两条查询都应返回 0
SELECT count(*) FROM sys_menu
 WHERE id IN (15, 330, 331, 333) OR path = '/m' OR path LIKE '/m/%';
SELECT count(*) FROM sys_role_menu WHERE menu_id IN (15, 330, 331, 333);
