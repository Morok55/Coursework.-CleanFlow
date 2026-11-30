import { GraduationCap } from 'lucide-react'
import { PageHeader } from '../components/ui'
import { authorConfig } from '../config/authorConfig'

export default function AboutPage() {
  const facts = [
    ['ФИО автора', authorConfig.fullName], ['Учебная группа', authorConfig.group],
    ['Контакты', authorConfig.contact],
    ['Опыт работы с технологиями', authorConfig.experience],
  ]
  return <>
    <PageHeader title="Об авторе" description="Сведения о курсовой работе и её разработчике" />
    <div className="two-columns align-start">
      <section className="panel form-panel stack">
        <div className="section-head"><h2><GraduationCap size={21} /> Информация о работе</h2></div>
        <dl className="details-grid single-column">
          <div><dt>Тема</dt><dd>Информационно-справочная система химчистки</dd></div>
          <div><dt>Дисциплина</dt><dd>Современные технологии программирования</dd></div>
          <div><dt>Руководитель</dt><dd>Эбрахим Али</dd></div>
          <div><dt>Учебное заведение</dt><dd>Финансовый университет при Правительстве Российской Федерации</dd></div>
          <div><dt>Начало разработки</dt><dd><time dateTime="2026-10-10">10 октября 2026 года</time></dd></div>
          <div><dt>Завершение разработки</dt><dd><time dateTime="2026-12-01">1 декабря 2026 года</time></dd></div>
          <div><dt>Проект</dt><dd>CleanFlow помогает оформлять заявки, учитывать изделия, отслеживать готовность заказов и анализировать работу химчистки.</dd></div>
          <div><dt>Технологии</dt><dd>React, Vite, Tailwind CSS, Recharts, Java 21, Spring Boot, Hibernate, PostgreSQL, Flyway и Docker Compose.</dd></div>
        </dl>
      </section>
      <section className="panel form-panel stack">
        <div className="section-head"><h2>Автор</h2></div>
        <dl className="details-grid single-column">{facts.map(([label, value]) => <div key={label}>
          <dt>{label}</dt><dd>{value || 'Заполняется автором'}</dd></div>)}</dl>
      </section>
    </div>
  </>
}
