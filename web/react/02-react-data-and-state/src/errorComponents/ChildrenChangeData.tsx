

export function ChildrenChangeData(props: { data: { name: string; status: boolean }[] }) {
    return (
        <button onClick={() => {
            props.data.push({name: 'Task 4', status: false});
            console.log('Data changed:', props.data);
        }}>
            点击更改数据哈哈哈哈
        </button>
    );
}