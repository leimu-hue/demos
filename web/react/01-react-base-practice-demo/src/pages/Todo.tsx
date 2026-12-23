import {TodoStats} from '../components/TodoStats'
import {TodoList} from '../components/TodoList'

type Todo = {
    name: string;
    status: boolean;
}

export function Todo() {
    const todoList: Todo[] = [
        { name: 'Learn React', status: true },
        { name: 'Learn TypeScript', status: false },
        { name: 'Build a Todo App', status: false },
    ];

    return (
        <>
            <TodoStats total={todoList.length} completed={todoList.filter(todo => todo.status).length} />
            <TodoList props={todoList} />
        </>
    );
}