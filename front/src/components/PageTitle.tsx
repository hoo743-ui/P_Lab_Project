import './components.css'

export default function PageTitle({ title, description }: { title: string; description?: string }) {
  return (
    <div className="ui-title">
      <h1>{title}</h1>
      {description && <p>{description}</p>}
    </div>
  )
}
