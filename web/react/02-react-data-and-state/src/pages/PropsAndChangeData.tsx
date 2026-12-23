// 单项数据传递与更新

import { useState } from "react";

import {ChildrenChangeDataByCallback} from "../components/ChildrenChangeDataByCallback";

export default function PropsAndChangeData() {
    const [count, setCount] = useState(0);

    return (
        <>
            <div>Count: {count}</div>
            <ChildrenChangeDataByCallback count={count} setCount={setCount} /> 
        </>
    );
}