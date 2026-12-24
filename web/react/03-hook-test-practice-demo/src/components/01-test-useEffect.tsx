// 如何使用 effect 以及相关注意点。
import { useEffect, useState } from "react"
import { fetchAllUsers, fetchUserById, type User } from "../client/query_mock"


/**
 * 坑点 1：依赖项写了 []，但 effect 内部用到了 props.userId。
 * effect 只会在组件挂载时执行一次，后续 userId 变化不会重新请求，
 * 页面会一直显示第一次请求到的用户（闭包捕获了旧的 userId）。
 *
 * 验证方式：切换 userId，控制台只在首次打印，页面上的名字也不会变。
 */
function ShowOtherPeople({userId} : {userId: string}) {
    const [user, setUser] = useState<User | null>(null);

    useEffect(() => {
        console.log("ShowOtherPeople [] effect 执行, userId = " + userId)
        const toGetUser = async () => {
            const user = await fetchUserById(userId);
            setUser(user);
        }
        toGetUser();
        // eslint-disable-next-line react-hooks/exhaustive-deps -- 故意演示漏写 userId 依赖的坑
    }, []);

    return (
        <>
        <div>当前选中用户</div>
        <div>{ user ? user.name : "暂无用户" }</div>
        </>
    );
}

/**
 * 正确写法：把 effect 里用到的 userId 放进依赖项。
 * - userId 变化时会重新执行 effect（先清理上一轮，再执行新一轮）。
 * - 用 cancelled 标记处理异步竞态：快速切换 userId 时，
 *   先发出的旧请求如果后返回，不会覆盖新请求的结果。
 * - 开发环境 StrictMode 下，挂载时 effect 会执行两次（setup -> cleanup -> setup），
 *   这是 React 故意用来暴露副作用的，生产环境只执行一次。
 */
function ShowOtherPeopleWithDeps({ userId }: { userId: string }) {
    // 记录“这次结果对应的是哪个 userId”，用它来推导是否还在加载
    const [result, setResult] = useState<{ userId: string; user: User | null } | null>(null);

    useEffect(() => {
        console.log("ShowOtherPeopleWithDeps [userId] effect 执行, userId = " + userId);
        let cancelled = false;

        fetchUserById(userId).then((user) => {
            if (!cancelled) {
                setResult({ userId, user });
            }
        });

        return () => {
            cancelled = true;
            console.log("清理上一轮 effect, userId = " + userId);
        };
    }, [userId]);

    // result 还是旧 userId 的结果，说明新一轮请求还没回来
    const loading = result?.userId !== userId;
    const user = loading ? undefined : result.user;

    return (
        <>
        <div>当前选中用户（正确依赖项）</div>
        <div>
            {loading ? "加载中..." : user ? user.name : "暂无用户"}
        </div>
        </>
    );
}

/**
 * 坑点 2：完全不写依赖项时，effect 在每次渲染后都会执行。
 * 如果 effect 里又调用了 setState，就会：
 * 渲染 -> effect -> setState -> 重新渲染 -> effect -> setState ... 形成无限循环。
 *
 * 这里为了能安全观察，限制最多自增 8 次并加了开关；
 * 真实业务里不加上限会导致页面卡死或报 "Maximum update depth exceeded"。
 */
function NoDepsLoopDemo() {
    const [enabled, setEnabled] = useState(false);
    const [count, setCount] = useState(0);

    // eslint-disable-next-line react-hooks/exhaustive-deps -- 故意不写依赖项，演示每次渲染后都执行
    useEffect(() => {
        if (!enabled) return;
        console.log("无依赖项 effect 执行, count = " + count);
        if (count < 8) {
            // eslint-disable-next-line react-hooks/set-state-in-effect -- 故意演示无依赖项 effect 里 setState 引发循环
            setCount((c) => c + 1);
        }
    }); // 注意：这里没有第二个参数，所以每次渲染后都会执行

    return (
        <>
        <div className="row">
            <button
                onClick={() => {
                    setCount(0);
                    setEnabled(true);
                }}
            >
                开始演示（无依赖项）
            </button>
            <button onClick={() => setEnabled(false)} disabled={!enabled}>
                停止
            </button>
        </div>
        <div>effect 触发计数：{count}</div>
        <div>
            {enabled && count >= 8
                ? "已自增 8 次后自动停止；不限制的话会无限循环"
                : "点击开始后观察控制台日志和计数变化"}
        </div>
        </>
    );
}

/**
 * [] 的合理用法：列表数据只在挂载时请求一次，不依赖任何 props/state。
 */
function ListAllUsers() {
    const [ allUser, setAllUser ] = useState<User[] | null>(null);
    const [ loading, setLoading ] = useState(true);

    useEffect(() => {
        console.log("ListAllUsers [] effect 执行（挂载时执行一次）");
        let cancelled = false;

        const toGetAllUsers = async () => {
            const users = await fetchAllUsers();
            if (!cancelled) {
                setAllUser(users);
                setLoading(false);
            }
        };
        toGetAllUsers();

        return () => {
            cancelled = true;
        };
    }, []);

    if (loading) {
        return <div>加载中...</div>;
    }

    return (
        <div>
            {allUser && allUser.length > 0 ? (
                <ul className="user-list">
                    {allUser.map((u) => (
                        <li key={u.id}>
                            {u.id} - {u.name} - {u.age} 岁
                        </li>
                    ))}
                </ul>
            ) : (
                <div>暂无用户</div>
            )}
        </div>
    );
}

const userIds = ['1', '2', '3']

export function TestUseEffect() {
    const [userId, setUserId] = useState('1')

    return (
        <main className="demo">
        <h1>useEffect 依赖项测试</h1>

        <section className="card">
            <h2>选择 userId（用来验证依赖项变化）</h2>
            <div className="row">
            {userIds.map((id) => (
                <button
                key={id}
                className={id === userId ? 'active' : ''}
                onClick={() => setUserId(id)}
                >
                用户 {id}
                </button>
            ))}
            </div>
            <p>
            当前 userId: <code>{userId}</code>
            </p>
        </section>

        <section className="card">
            <h2>1. 写了 []（错误示例）</h2>
            <ShowOtherPeople userId={userId} />
            <p className="tip">
            切换 userId 后名字不变：effect 只在挂载时执行一次，闭包捕获的是首次的 userId。
            </p>
        </section>

        <section className="card">
            <h2>2. 写了依赖项 [userId]（正确示例）</h2>
            <ShowOtherPeopleWithDeps userId={userId} />
            <p className="tip">
            切换 userId 会重新请求；控制台可看到旧 effect 的清理日志，以及 StrictMode 下的双次执行。
            </p>
        </section>

        <section className="card">
            <h2>3. 不写依赖项（危险示例）</h2>
            <NoDepsLoopDemo />
            <p className="tip">
            没有第二个参数时每次渲染都会执行。effect 里 setState 会触发无限循环，这里限制为 8 次避免页面卡死。
            </p>
        </section>

        <section className="card">
            <h2>4. [] 的合理用法：挂载时加载列表</h2>
            <ListAllUsers />
        </section>
        </main>
    )
}