export type User = {
    id: string;
    name: string;
    age: number;
}

const users: User[] = [
    {
        id: "1",
        name: "小明",
        age: 10
    },
    {
        id: "2",
        name: "张三",
        age: 10
    },
    {
        id: "3",
        name: "李四",
        age: 10
    }
]

export function fetchAllUsers() {
    return Promise.resolve(users);
}

export function fetchUserById(userId: string) {
    const filterUsers = users.filter(t => t.id === userId);
    return Promise.resolve(filterUsers.length == 0 ? null : filterUsers[0]);
}