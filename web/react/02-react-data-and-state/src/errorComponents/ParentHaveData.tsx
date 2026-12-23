// 直接更改父节点数据无法正常刷新页面数据

import { ChildrenChangeData } from "./ChildrenChangeData";

export function ParentHaveData() {
    let data = [
        {name: 'Task 1', status: true},
        {name: 'Task 2', status: false},
        {name: 'Task 3', status: true}
    ]

    let dataList = [];
    
    for (let i = 0; i < data.length; i++) {
        dataList.push(<div>{data[i].name}</div>)
    }
    return (
        <>
        {dataList}
        <ChildrenChangeData data={data} />
        </>
    );
}