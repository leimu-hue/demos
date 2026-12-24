// 如何使用 ref 以及相关注意点。
import { useEffect, useRef, useState } from "react"


/**
 * 坑点 1：修改 ref.current 不会触发组件重新渲染。
 * - ref 返回的是同一个对象，跨渲染保持不变；
 * - ref.current 适合存“不需要显示到界面上、变化不需要触发渲染”的数据
 *   （定时器 id、DOM 节点、上一次的值、最新回调等）。
 *
 * 验证方式：
 * 1. 点击“ref.current + 1”，控制台数值在增加，但页面没有任何变化；
 * 2. 再点击“setState 触发重新渲染”，把 ref 当前值同步到页面，才能看到最新值。
 */
function RefNoRerenderDemo() {
    const countRef = useRef(0);
    const [renderTick, setRenderTick] = useState(0);
    const [syncedRefValue, setSyncedRefValue] = useState(0);

    const increaseRef = () => {
        countRef.current += 1;
        console.log("ref.current = " + countRef.current + "（不会触发渲染）");
    };

    const syncRefToScreen = () => {
        setSyncedRefValue(countRef.current);
        setRenderTick((tick) => tick + 1);
    };

    return (
        <>
        <div className="row">
            <button onClick={increaseRef}>ref.current + 1（不触发渲染）</button>
            <button onClick={syncRefToScreen}>setState 触发重新渲染</button>
        </div>
        <div>state 渲染次数：{renderTick}</div>
        <div>页面上同步的 ref 值：{syncedRefValue}</div>
        <div>控制台里的真实 ref.current：请在 DevTools 查看最新日志</div>
        </>
    );
}

/**
 * 常见用法 1：通过 ref 获取 DOM 节点并操作（聚焦输入框）。
 */
function DomRefFocusDemo() {
    const inputRef = useRef<HTMLInputElement>(null);

    const focusInput = () => {
        inputRef.current?.focus();
    };

    return (
        <>
        <div className="row">
            <input ref={inputRef} placeholder="点击按钮让我聚焦" />
            <button onClick={focusInput}>聚焦输入框</button>
        </div>
        <p className="tip">
            ref 绑定到 DOM 后，inputRef.current 就是真实的 input 元素；
            初始渲染时它是 null，所以使用可选链或判空。
        </p>
        </>
    );
}

/**
 * 常见用法 2：用 ref 存定时器 id，避免每次渲染丢失。
 * 如果把定时器 id 存在普通局部变量里，每次渲染都会重新赋值，无法正确清理，
 * 可能造成重复定时器或内存泄漏。
 */
function TimerRefDemo() {
    const [seconds, setSeconds] = useState(0);
    const timerRef = useRef<number | null>(null);

    const startTimer = () => {
        if (timerRef.current !== null) return;
        timerRef.current = window.setInterval(() => {
            setSeconds((s) => s + 1);
        }, 1000);
        console.log("定时器已启动，timerRef.current = " + timerRef.current);
    };

    const stopTimer = () => {
        if (timerRef.current === null) return;
        window.clearInterval(timerRef.current);
        console.log("定时器已停止，timerRef.current = " + timerRef.current);
        timerRef.current = null;
    };

    // 组件卸载时清理定时器，避免泄漏
    useEffect(() => {
        return () => {
            if (timerRef.current !== null) {
                window.clearInterval(timerRef.current);
                timerRef.current = null;
            }
        };
    }, []);

    return (
        <>
        <div className="row">
            <button onClick={startTimer}>开始计时</button>
            <button onClick={stopTimer}>停止计时</button>
        </div>
        <div>已计时：{seconds} 秒</div>
        <p className="tip">
            timerRef 存的是定时器 id，修改它不会触发渲染；计时数字变化才由 state 驱动渲染。
        </p>
        </>
    );
}

/**
 * 常见用法 3：用 ref 保存最新值，解决闭包捕获旧 state 的问题。
 * 定时器/事件回调在创建时捕获了当时的 count 值，后续 count 变化，
 * 回调里读到的闭包变量仍然是旧值；通过同步更新的 ref.current 可以拿到最新值。
 *
 * 验证方式：
 * 1. 先点击“count + 1”几次；
 * 2. 点击“启动定时器”，观察下面日志：
 *    - state 列一直是启动时捕获的旧值（闭包坑）
 *    - ref 列是点击按钮后的最新值
 */
function LatestValueRefDemo() {
    const [count, setCount] = useState(0);
    const latestCountRef = useRef(0);
    const timerRef = useRef<number | null>(null);
    const [logs, setLogs] = useState<string[]>([]);

    const increaseCount = () => {
        const next = count + 1;
        setCount(next);
        latestCountRef.current = next;
    };

    const startInterval = () => {
        if (timerRef.current !== null) return;
        timerRef.current = window.setInterval(() => {
            const message = "闭包里的 state = " + count + "，ref.current = " + latestCountRef.current;
            console.log(message);
            setLogs((prev) => [...prev.slice(-4), message]);
        }, 1000);
    };

    const stopInterval = () => {
        if (timerRef.current === null) return;
        window.clearInterval(timerRef.current);
        timerRef.current = null;
    };

    useEffect(() => {
        return () => {
            if (timerRef.current !== null) {
                window.clearInterval(timerRef.current);
                timerRef.current = null;
            }
        };
    }, []);

    return (
        <>
        <div className="row">
            <button onClick={increaseCount}>count + 1</button>
            <button onClick={startInterval}>启动定时器</button>
            <button onClick={stopInterval}>停止定时器</button>
        </div>
        <div>当前 count：{count}</div>
        <ul className="user-list">
            {logs.map((log, index) => (
                <li key={index}>{log}</li>
            ))}
        </ul>
        <p className="tip">
            注意：在异步回调里要拿最新 state，除了用 ref，也可以优先考虑函数式更新
            （setCount(c =&gt; c + 1)）或把依赖写进 effect。
        </p>
        </>
    );
}

export function TestUseRef() {
    return (
        <main className="demo">
        <h1>useRef 测试</h1>

        <section className="card">
            <h2>1. ref 变化不触发渲染</h2>
            <RefNoRerenderDemo />
            <p className="tip">
                ref.current 改变不会让组件重新渲染，别把它当 state 用来驱动界面。
            </p>
        </section>

        <section className="card">
            <h2>2. 获取 DOM 节点：输入框聚焦</h2>
            <DomRefFocusDemo />
        </section>

        <section className="card">
            <h2>3. 存定时器 id，避免重复创建与泄漏</h2>
            <TimerRefDemo />
        </section>

        <section className="card">
            <h2>4. 存最新值，解决闭包读到旧值</h2>
            <LatestValueRefDemo />
        </section>
        </main>
    );
}
