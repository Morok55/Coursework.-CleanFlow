INSERT INTO categories(name, description, created_at, updated_at) VALUES
('Верхняя одежда','Пальто, куртки и другие сезонные вещи',now(),now()),
('Повседневная одежда','Деловые вещи и одежда на каждый день',now(),now()),
('Деликатные изделия','Уход за тканями, требующими особой обработки',now(),now()),
('Домашний текстиль','Ковры, шторы и постельные принадлежности',now(),now()),
('Обувь и аксессуары','Уход за кожей, замшей и текстильной обувью',now(),now())
ON CONFLICT DO NOTHING;

INSERT INTO services(category_id,name,description,price,duration_days,active,created_at,updated_at)
SELECT c.id, v.name, v.description, v.price, v.days, true, now(), now()
FROM (VALUES
('Верхняя одежда','Химчистка пальто','Удаление загрязнений и финишная обработка шерстяных тканей.',1690,3),
('Верхняя одежда','Химчистка пуховика','Деликатная обработка и восстановление объёма наполнителя.',1890,4),
('Верхняя одежда','Химчистка куртки','Чистка подкладки, карманов и внешней ткани.',1290,3),
('Верхняя одежда','Химчистка плаща','Очистка сезонных плащей и тренчей.',1390,3),
('Повседневная одежда','Химчистка пиджака','Очистка ткани с сохранением формы и отпариванием.',890,2),
('Повседневная одежда','Химчистка брюк','Удаление загрязнений, утюжка со стрелками по запросу.',590,2),
('Повседневная одежда','Химчистка рубашки','Обработка воротника и манжет с финишной утюжкой.',490,1),
('Повседневная одежда','Химчистка платья','Обработка ткани с учётом рекомендаций по уходу.',990,3),
('Повседневная одежда','Химчистка костюма','Комплексная обработка пиджака и брюк.',1390,3),
('Деликатные изделия','Чистка шёлковой блузки','Щадящая обработка натурального шёлка.',850,3),
('Деликатные изделия','Чистка шерстяного свитера','Чистка и аккуратная сушка с сохранением формы.',790,2),
('Деликатные изделия','Чистка свадебного платья','Обработка подола, подкладки и декоративных деталей.',3990,7),
('Домашний текстиль','Чистка ковра','Глубокая чистка небольшого ковра с сушкой.',1990,5),
('Домашний текстиль','Чистка штор','Снятие пыли и отпаривание одного полотна.',1190,4),
('Домашний текстиль','Чистка пледа','Чистка и восстановление мягкости ткани.',1090,3),
('Домашний текстиль','Чистка одеяла','Обработка наполнителя и полная сушка.',1490,4),
('Домашний текстиль','Чистка подушки','Удаление загрязнений с чехла и наполнителя.',790,3),
('Обувь и аксессуары','Чистка обуви','Чистка подошвы, внешнего покрытия и шнурков.',1590,5),
('Обувь и аксессуары','Чистка кожаной сумки','Очистка кожи и защитная финишная обработка.',2190,5),
('Обувь и аксессуары','Чистка замшевых изделий','Щадящая очистка и восстановление ворса.',2490,6)
) AS v(category,name,description,price,days) JOIN categories c ON c.name=v.category;

-- Общие номера и даты связывают демонстрационные заказы, позиции и историю в пределах транзакции.
CREATE TEMP TABLE demo_orders ON COMMIT DROP AS
WITH samples AS (
  SELECT g,
         CASE WHEN g <= 18 THEN (ARRAY['NEW','ACCEPTED','IN_PROGRESS','READY','COMPLETED','CANCELLED'])[1+(g-1)%6]
              WHEN g%7=0 THEN 'CANCELLED'
              WHEN g%7=1 THEN 'READY'
              WHEN g%7=2 THEN 'IN_PROGRESS'
              ELSE 'COMPLETED' END AS status
  FROM generate_series(1,60) AS g
)
SELECT g AS n, nextval('order_number_seq') AS number,
       (SELECT id FROM users WHERE email = (CASE WHEN (g-1)%15=0 THEN 'client' ELSE 'client'||(1+(g-1)%15) END)||'@cleanflow.test') AS client_id,
       (SELECT id FROM users WHERE email = (CASE WHEN g%2=0 THEN 'employee' ELSE 'employee2' END)||'@cleanflow.test') AS staff_id,
       status,
       now()-make_interval(days => greatest(0,(g-1)/2+g%7-g%4) + CASE WHEN status IN ('READY','COMPLETED') THEN 3 ELSE 0 END,
                           hours => g%8+1) AS created
  FROM samples;

INSERT INTO orders(order_number,client_id,employee_id,status,total_amount,comment,created_at,accepted_at,due_date,ready_at,completed_at,updated_at)
SELECT 'CF-'||lpad(number::text,greatest(6,length(number::text)),'0'), client_id,
       CASE WHEN status NOT IN ('NEW','CANCELLED') THEN staff_id END,
       status,0,CASE WHEN n%4=0 THEN 'Проверьте загрязнения перед обработкой' END,created,
       CASE WHEN status NOT IN ('NEW','CANCELLED') THEN created+interval '30 minutes' END,
       CASE WHEN status NOT IN ('NEW','CANCELLED') THEN ((created+interval '30 minutes') at time zone 'Europe/Moscow')::date+(2+n%5) END,
       CASE WHEN status IN ('READY','COMPLETED') THEN created+interval '2 days' END,
       CASE WHEN status='COMPLETED' THEN created+interval '3 days' END,now()
FROM demo_orders;

WITH ranked AS (SELECT *, row_number() OVER (ORDER BY id) AS position FROM services)
INSERT INTO order_items(order_id,service_id,service_name,quantity,unit_price,duration_days,item_description)
SELECT o.id,s.id,s.name,1+(d.n+p)%3,s.price,s.duration_days,
       CASE WHEN p=1 THEN 'Проверить загрязнения при приёме' ELSE 'Осмотр изделия при приёме' END
FROM demo_orders d JOIN orders o ON o.order_number='CF-'||lpad(d.number::text,greatest(6,length(d.number::text)),'0')
CROSS JOIN LATERAL generate_series(1, CASE WHEN d.n%5=0 THEN 1 ELSE 2 END) p
JOIN ranked s ON s.position=1+(d.n*3+7*p)%20;

-- Для каждого заказа записываем последовательность событий до его текущего статуса.
INSERT INTO order_status_history(order_id,changed_by,old_status,new_status,comment,changed_at)
SELECT o.id, CASE WHEN h.step=1 OR d.status='CANCELLED' THEN d.client_id ELSE d.staff_id END,
       CASE WHEN h.step=1 THEN NULL ELSE transitions.statuses[h.step-1] END,
       transitions.statuses[h.step], NULL,
       CASE transitions.statuses[h.step] WHEN 'ACCEPTED' THEN o.accepted_at
            WHEN 'READY' THEN o.ready_at WHEN 'COMPLETED' THEN o.completed_at
            WHEN 'NEW' THEN o.created_at ELSE o.created_at+interval '1 hour' END
FROM demo_orders d JOIN orders o ON o.order_number='CF-'||lpad(d.number::text,greatest(6,length(d.number::text)),'0')
CROSS JOIN LATERAL (
  SELECT CASE WHEN d.status='CANCELLED' THEN ARRAY['NEW','CANCELLED']
         ELSE (ARRAY['NEW','ACCEPTED','IN_PROGRESS','READY','COMPLETED'])[:array_position(ARRAY['NEW','ACCEPTED','IN_PROGRESS','READY','COMPLETED'],d.status)]
         END AS statuses
) transitions
CROSS JOIN LATERAL generate_subscripts(transitions.statuses,1) AS h(step);

UPDATE orders o SET total_amount=(SELECT sum(i.quantity*i.unit_price) FROM order_items i WHERE i.order_id=o.id)
FROM demo_orders d WHERE o.order_number='CF-'||lpad(d.number::text,greatest(6,length(d.number::text)),'0');
