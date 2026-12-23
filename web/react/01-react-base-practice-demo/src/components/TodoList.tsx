

export function TodoList({props}: { props?: { name: string; status: boolean }[] }) {
    if(!props) {
        return <div>No todos available.</div>;
    }
    return (
        <div>
            {props.map((todo, index) => (
                <div className="todo-item" key={index}>
                    <span>{todo.name}</span>
                    <span>{todo.status ? 'Completed' : 'Pending'}</span>
                </div>
            ))}
        </div>
    );
}