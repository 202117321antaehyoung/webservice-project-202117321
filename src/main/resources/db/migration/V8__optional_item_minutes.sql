-- 12/8 2차 (design.md 12-5): 할 일의 걸리는 시간은 선택. 시간을 하나도 안 적은 루틴은 하루 시간을 알 수 없어서 비워 둔다
-- MODIFY COLUMN은 MySQL 문법이고 H2(MySQL 호환 모드)도 읽는다. CHECK ck_routines_minutes(1~1440)는 그대로 둔다 (NULL은 통과)
ALTER TABLE routines MODIFY COLUMN daily_minutes INT NULL;
