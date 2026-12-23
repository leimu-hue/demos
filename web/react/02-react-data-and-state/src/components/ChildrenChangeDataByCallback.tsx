

export function ChildrenChangeDataByCallback({count, setCount}: {count: number, setCount: React.Dispatch<React.SetStateAction<number>>}) {
    return (
        <>
            <div>Count: {count}</div>
            <button onClick={() => {
                alert("我要更改数据了");
                setCount(count + 1);
            }}>Increment</button>
        </>
    );
}