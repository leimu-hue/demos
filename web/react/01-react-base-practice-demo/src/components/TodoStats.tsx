

export function TodoStats({ total, completed }: { total: number; completed: number }) {
  return (
    <div className="todo-stats">
      <span>Total: {total}</span>
      <span>Completed: {completed}</span>
    </div>
  )
}