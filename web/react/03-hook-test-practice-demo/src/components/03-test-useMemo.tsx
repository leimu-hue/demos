// 如何使用 useMemo 以及相关注意点。
import { useMemo, useState } from "react"
import type { User } from "../client/query_mock"

const allUsers: User[] = [
    { id: "1", name: "小明", age: 10 },
    { id: "2", name: "张三", age: 10 },
    { id: "3", name: "李四", age: 10 },
]

/**
 * 正向案例：依赖项写全 [keyword]。
 * 点击“无关 state + 1”触发重新渲染时，keyword 没变，useMemo 不会重新计算，时间戳保持不变；
 * 修改关键字后 keyword 变化，useMemo 才重新计算，时间戳和筛选结果更新。
 */
function CorrectUseMemo() {
    const [keyword, setKeyword] = useState("");
    const [unrelatedCount, setUnrelatedCount] = useState(0);

    const result = useMemo(() => {
        console.log("正向案例：useMemo 重新计算, keyword = " + keyword);
        return {
            users: allUsers.filter((u) => u.name.includes(keyword)),
            // eslint-disable-next-line react-hooks/purity -- 演示用时间戳：观察 useMemo 是否重新计算
            computedAt: Date.now(),
        };
    }, [keyword]);

    return (
        <>
        <div className="row">
            <input
                value={keyword}
                placeholder="输入姓名关键字过滤"
                onChange={(e) => setKeyword(e.target.value)}
            />
            <button onClick={() => setUnrelatedCount((c) => c + 1)}>
                无关 state + 1（当前 {unrelatedCount}）
            </button>
        </div>
        <div>筛选结果：{result.users.map((u) => u.name).join("、") || "无"}</div>
        <div>计算时间戳：{result.computedAt}</div>
        <p className="tip">
            点“无关 state + 1”时间戳不变；输入关键字后时间戳和列表才变化。
        </p>
        </>
    );
}

/**
 * 反向案例：依赖项写成 []，但 useMemo 内部用到了 keyword。
 * 缓存永远是首次（keyword 为空）的筛选结果，输入关键字后列表不会更新。
 * 注意：useMemo 只做性能优化，不要在里面做请求、改 DOM 等副作用，副作用应放 useEffect。
 */
function WrongUseMemo() {
    const [keyword, setKeyword] = useState("");
    const [unrelatedCount, setUnrelatedCount] = useState(0);

    const filteredUsers = useMemo(() => {
        console.log("反向案例：useMemo 只在首次计算, keyword = " + keyword);
        return allUsers.filter((u) => u.name.includes(keyword));
        // eslint-disable-next-line react-hooks/exhaustive-deps -- 故意漏写 keyword 依赖，演示缓存旧值的坑
    }, []);

    return (
        <>
        <div className="row">
            <input
                value={keyword}
                placeholder="输入姓名关键字过滤"
                onChange={(e) => setKeyword(e.target.value)}
            />
            <button onClick={() => setUnrelatedCount((c) => c + 1)}>
                无关 state + 1（当前 {unrelatedCount}）
            </button>
        </div>
        <div>筛选结果：{filteredUsers.map((u) => u.name).join("、") || "无"}</div>
        <p className="tip">
            输入关键字后列表永远不变，控制台也只会在首次打印一次。
        </p>
        </>
    );
}

/**
 * 反向案例 2：依赖项是一个每次渲染都新建的对象。
 * useMemo 用 Object.is 比较依赖项，每次渲染 options 都是新对象引用，
 * 所以即使 keyword 没变，useMemo 也会每次都重新计算，缓存完全失效。
 *
 * 验证方式：点击“无关 state + 1”，时间戳每次都会变化，控制台也每次都会打印。
 */
function UnstableDepsUseMemo() {
    const [keyword, setKeyword] = useState("");
    const [unrelatedCount, setUnrelatedCount] = useState(0);

    // 每次渲染都会创建一个新对象
    // eslint-disable-next-line react-hooks/exhaustive-deps -- 故意把每次渲染新建的对象放进依赖项，演示缓存失效
    const options = { keyword };

    const result = useMemo(() => {
        console.log("反向案例 2：依赖项引用每次都变，useMemo 每次重新计算");
        return {
            users: allUsers.filter((u) => u.name.includes(options.keyword)),
            // eslint-disable-next-line react-hooks/purity -- 演示用时间戳：观察 useMemo 是否重新计算
            computedAt: Date.now(),
        };
    }, [options]);

    return (
        <>
        <div className="row">
            <input
                value={keyword}
                placeholder="输入姓名关键字过滤（可改可不改）"
                onChange={(e) => setKeyword(e.target.value)}
            />
            <button onClick={() => setUnrelatedCount((c) => c + 1)}>
                无关 state + 1（当前 {unrelatedCount}）
            </button>
        </div>
        <div>筛选结果：{result.users.map((u) => u.name).join("、") || "无"}</div>
        <div>计算时间戳：{result.computedAt}</div>
        <p className="tip">
            每次点击“无关 state + 1”时间戳都会变：依赖项是新对象，useMemo 永远重新计算。
            正确做法是把依赖写成基本类型 [keyword]，或对对象本身使用 useMemo 缓存。
        </p>
        </>
    );
}

export function TestUseMemo() {
    return (
        <main className="demo">
        <h1>useMemo 测试</h1>

        <section className="card">
            <h2>1. 正向案例：依赖项写全 [keyword]</h2>
            <CorrectUseMemo />
        </section>

        <section className="card">
            <h2>2. 反向案例：依赖项写成 []（缓存旧值）</h2>
            <WrongUseMemo />
        </section>

        <section className="card">
            <h2>3. 反向案例：依赖项每次都是新对象（永远重新计算）</h2>
            <UnstableDepsUseMemo />
        </section>
        </main>
    );
}
