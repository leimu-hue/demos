// 如何使用 useReducer 以及相关注意点。
import { useReducer, useState } from "react"

type CounterState = {
    count: number;
}

type CounterAction =
    | { type: "increment"; step?: number }
    | { type: "decrement" }
    | { type: "reset" };

/**
 * 正向案例：reducer 是纯函数，只根据旧 state 和 action 计算并返回新 state。
 * 每次更新都返回新对象 { ...state, count: ... }，引用发生变化，
 * useReducer 才能检测到 state 变化并触发组件重新渲染。
 */
function counterReducer(state: CounterState, action: CounterAction): CounterState {
    switch (action.type) {
        case "increment":
            return { ...state, count: state.count + (action.step ?? 1) };
        case "decrement":
            return { ...state, count: state.count - 1 };
        case "reset":
            return { ...state, count: 0 };
        default:
            return state;
    }
}

function CorrectUseReducer() {
    const [state, dispatch] = useReducer(counterReducer, { count: 0 });

    return (
        <>
        <div className="row">
            <button onClick={() => dispatch({ type: "increment" })}>+1</button>
            <button onClick={() => dispatch({ type: "increment", step: 5 })}>+5</button>
            <button onClick={() => dispatch({ type: "decrement" })}>-1</button>
            <button onClick={() => dispatch({ type: "reset" })}>重置</button>
        </div>
        <div>当前 count：{state.count}</div>
        <p className="tip">
            更新逻辑集中在 reducer 里，组件只负责 dispatch action。
        </p>
        </>
    );
}

type BadState = {
    count: number;
}

type BadAction = {
    type: "increment";
}

/**
 * 反向案例：在 reducer 里直接修改原 state，并返回同一个对象引用。
 * useReducer 会用 Object.is 比较新旧 state，引用没变就认为状态没变化，
 * 因此不会触发重新渲染，页面上的 count 永远不变。
 *
 * 注意：
 * 1. reducer 必须是纯函数，不能直接修改 state，也不能在里面做副作用（请求、改 DOM 等）。
 * 2. 开发环境 StrictMode 会重复调用 reducer 来暴露不纯的写法，
 *    直接修改 state 会被重复累加，更难排查。
 */
function badReducer(state: BadState, action: BadAction): BadState {
    if (action.type === "increment") {
        // 错误：直接修改原 state 并返回同一个对象
        state.count += 1;
        return state;
    }
    return state;
}

function WrongUseReducer() {
    const [state, dispatch] = useReducer(badReducer, { count: 0 });

    const handleIncrement = () => {
        console.log("dispatch 前读到的 state.count：" + state.count);
        dispatch({ type: "increment" });
    };

    return (
        <>
        <div className="row">
            <button onClick={handleIncrement}>+1（直接修改 state）</button>
        </div>
        <div>页面上的 count：{state.count}</div>
        <p className="tip">
            点击按钮后页面上的 count 不会变：返回的是同一个对象引用，useReducer 认为状态没变。
        </p>
        </>
    );
}

type LoadState = {
    status: "idle" | "loading" | "success";
    data: string;
    error: string | null;
}

type LoadAction =
    | { type: "start" }
    | { type: "success"; data: string };

function loadReducer(state: LoadState, action: LoadAction): LoadState {
    switch (action.type) {
        case "start":
            // 一次 action 同时把三个关联字段更新到“加载中”状态
            return { status: "loading", data: "", error: null };
        case "success":
            // 一次 action 同时更新 status、data、error
            return { status: "success", data: action.data, error: null };
        default:
            return state;
    }
}

function wait(ms: number) {
    return new Promise((resolve) => setTimeout(resolve, ms));
}

// 演示用：累计渲染次数，重点看点击按钮后的增量
const loadRenderCounts = {
    useState: 0,
    useReducer: 0,
};

/**
 * 补充案例：多个关联字段用 useState 和 useReducer 更新时的渲染次数。
 * 注意：React 18+ 有自动批处理（Automatic Batching），
 * 在同一个事件/同一个异步 tick 里连续调用多次 setState，会合并成 1 次渲染，
 * 并不是只要用了多个 useState 就一定渲染很多次。
 * 真正容易产生多次渲染的是：更新分散在多个 await / 定时器 / 多个 effect 阶段。
 */
function RelatedFieldsUseState() {
    const [status, setStatus] = useState<LoadState["status"]>("idle");
    const [data, setData] = useState("");
    const [error, setError] = useState<string | null>(null);

    // eslint-disable-next-line react-hooks/immutability -- 演示用：统计累计渲染次数
    loadRenderCounts.useState += 1;

    const updateTogether = () => {
        // 同一事件里连续调用 3 次 setState，React 会自动批处理成 1 次渲染
        setStatus("success");
        setData("用户数据");
        setError(null);
    };

    const updateStepByStep = async () => {
        setStatus("loading");       // 渲染第 1 次
        await wait(300);
        setData("用户数据");         // 渲染第 2 次
        await wait(300);
        setStatus("success");       // 渲染第 3 次
        setError(null);
    };

    return (
        <div className="memo-child">
            <strong>多个 useState 字段</strong>
            <div>累计渲染次数：{loadRenderCounts.useState}</div>
            <div>状态：{status} / 数据：{data || "暂无"} / 错误：{error ?? "无"}</div>
            <div className="row">
                <button onClick={updateTogether}>同一事件连续 setState 3 次</button>
                <button onClick={updateStepByStep}>分步异步更新</button>
            </div>
        </div>
    );
}

function RelatedFieldsUseReducer() {
    const [state, dispatch] = useReducer(loadReducer, {
        status: "idle",
        data: "",
        error: null,
    });

    // eslint-disable-next-line react-hooks/immutability -- 演示用：统计累计渲染次数
    loadRenderCounts.useReducer += 1;

    const updateTogether = () => {
        // 一次 dispatch 同时更新全部关联字段，只渲染 1 次
        dispatch({ type: "success", data: "用户数据" });
    };

    const updateStepByStep = async () => {
        dispatch({ type: "start" });                              // 渲染第 1 次
        await wait(600);
        dispatch({ type: "success", data: "用户数据" });           // 渲染第 2 次（data 和 status 一起更新）
    };

    return (
        <div className="memo-child">
            <strong>一个 state 对象 + useReducer</strong>
            <div>累计渲染次数：{loadRenderCounts.useReducer}</div>
            <div>
                状态：{state.status} / 数据：{state.data || "暂无"} / 错误：{state.error ?? "无"}
            </div>
            <div className="row">
                <button onClick={updateTogether}>一次 dispatch 更新全部字段</button>
                <button onClick={updateStepByStep}>分步异步更新</button>
            </div>
        </div>
    );
}

export function TestUseReducer() {
    return (
        <main className="demo">
        <h1>useReducer 测试</h1>

        <section className="card">
            <h2>1. 正向案例：不可变更新，返回新 state</h2>
            <CorrectUseReducer />
        </section>

        <section className="card">
            <h2>2. 反向案例：直接修改 state，返回原引用</h2>
            <WrongUseReducer />
        </section>

        <section className="card">
            <h2>3. 什么时候用 useState / useReducer</h2>
            <p className="tip">
                <strong>用 useState：</strong>
                状态简单、彼此独立，只有一个值或少量字段；更新逻辑简单，直接 setState 就能表达清楚。
                例如：输入框的值、弹窗开关、单个计数器。
            </p>
            <p className="tip">
                <strong>用 useReducer：</strong>
                状态包含多个互相关联的字段，或状态转换规则较多、有明确动作（加载中/成功/失败、增删改/重置等）；
                希望把更新逻辑集中到组件外的纯函数 reducer 里，方便复用和测试。
                例如：表单、列表加载状态、购物车、带多种操作的实体。
            </p>
            <p className="tip">
                两者都能触发重新渲染，也都要求不可变更新；没有绝对优劣，状态简单时不必强行使用 useReducer。
            </p>
        </section>

        <section className="card">
            <h2>4. 补充案例：多个关联字段的更新与渲染次数</h2>
            <div className="memo-children">
                <RelatedFieldsUseState />
                <RelatedFieldsUseReducer />
            </div>
            <p className="tip">
                React 18+ 会自动批处理同一个事件/同一个异步 tick 里的多次 setState，
                所以“同一事件连续 setState 3 次”双方都只增加 1 次渲染。
                但更新分散到多个 await / 定时器时，每个阶段都会触发渲染：
                useState 需要分别维护多个字段，容易在不同阶段产生多次渲染和中间状态；
                useReducer 可以把一组关联字段的更新收敛到一个 action 里，一次 dispatch 原子更新全部字段。
            </p>
            <p className="tip">
                渲染次数为累计值，包含首次挂载与 StrictMode 的重复渲染，重点对比点击按钮后的增量。
            </p>
        </section>
        </main>
    );
}
