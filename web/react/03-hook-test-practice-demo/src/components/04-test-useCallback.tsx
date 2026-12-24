// 如何使用 useCallback 以及相关注意点。
import { memo, useCallback, useState } from "react"

type ChildProps = {
    kind: "wrong" | "correct";
    onAction: () => void;
}

// 演示用：记录子组件累计渲染次数
const renderCounts: Record<ChildProps["kind"], number> = {
    wrong: 0,
    correct: 0,
};

/**
 * React.memo 会浅比较“所有 props”（逐项用 Object.is 比较）：
 * 只要任意一个 prop 的值/引用变了，子组件就会重新渲染；
 * 只有所有 props 都没变时，才会跳过本次渲染。
 *
 * 本例中 kind 是稳定字符串，所以关键看 onAction：
 * - 每次渲染都新建函数 → 浅比较不相等 → memo 失效；
 * - useCallback 保持同一函数引用 → 所有 props 都没变 → 跳过渲染。
 * 同理，如果传入内联对象 config={{ theme }}、内联数组等，也会让 memo 失效。
 */
const CallbackChild = memo(function CallbackChild({ kind, onAction }: ChildProps) {
    // eslint-disable-next-line react-hooks/immutability -- 仅用于演示：统计子组件累计渲染次数
    renderCounts[kind] += 1;

    return (
        <div className="memo-child">
            <div>子组件累计渲染次数：{renderCounts[kind]}</div>
            <button onClick={onAction}>调用父组件传入的回调</button>
        </div>
    );
});

/**
 * 反向案例：不使用 useCallback。
 * 每次父组件重新渲染都会创建一个新的 handleClick 函数，
 * 导致 CallbackChild 的 memo 失效，点击“父组件无关 state + 1”时子组件也跟着重新渲染。
 */
function WrongUseCallback() {
    const [count, setCount] = useState(0);

    const handleClick = () => {
        console.log("反向案例：子组件触发了父组件传入的回调");
    };

    return (
        <>
        <div className="row">
            <button onClick={() => setCount((c) => c + 1)}>
                父组件无关 state + 1（当前 {count}）
            </button>
        </div>
        <CallbackChild kind="wrong" onAction={handleClick} />
        <p className="tip">
            每次点击父组件按钮，子组件渲染次数都会 +1。
        </p>
        </>
    );
}

/**
 * 正向案例：使用 useCallback 缓存函数引用。
 * 依赖项为 []，因为回调里只用到了稳定的 console.log；
 * 父组件无关 state 变化时 handleClick 引用不变，CallbackChild 不会重新渲染。
 *
 * 注意：useCallback(fn, deps) 等价于 useMemo(() => fn, deps)；
 * 回调里如果用到了 props/state，一定要写进依赖项，否则会捕获旧值。
 */
function CorrectUseCallback() {
    const [count, setCount] = useState(0);

    const handleClick = useCallback(() => {
        console.log("正向案例：子组件触发了父组件传入的回调");
    }, []);

    return (
        <>
        <div className="row">
            <button onClick={() => setCount((c) => c + 1)}>
                父组件无关 state + 1（当前 {count}）
            </button>
        </div>
        <CallbackChild kind="correct" onAction={handleClick} />
        <p className="tip">
            多次点击父组件按钮，子组件渲染次数保持不变。
        </p>
        </>
    );
}

export function TestUseCallback() {
    return (
        <main className="demo">
        <h1>useCallback 测试</h1>

        <section className="card">
            <h2>1. 反向案例：没有 useCallback（函数引用每次变化）</h2>
            <WrongUseCallback />
        </section>

        <section className="card">
            <h2>2. 正向案例：使用 useCallback（函数引用稳定）</h2>
            <CorrectUseCallback />
        </section>
        </main>
    );
}
