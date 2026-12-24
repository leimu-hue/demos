import { useState } from 'react'
import './App.css'
import { TestUseEffect } from './components/01-test-useEffect'
import { TestUseRef } from './components/02-test-useRef'
import { TestUseMemo } from './components/03-test-useMemo'
import { TestUseCallback } from './components/04-test-useCallback'
import { TestUseReducer } from './components/05-test-useReducer'

const demos = [
  { key: 'useEffect', label: '01 useEffect 依赖项', Component: TestUseEffect },
  { key: 'useRef', label: '02 useRef', Component: TestUseRef },
  { key: 'useMemo', label: '03 useMemo', Component: TestUseMemo },
  { key: 'useCallback', label: '04 useCallback', Component: TestUseCallback },
  { key: 'useReducer', label: '05 useReducer', Component: TestUseReducer },
] as const

type DemoKey = (typeof demos)[number]['key']

function App() {
  const [activeKey, setActiveKey] = useState<DemoKey>('useEffect')
  const ActiveDemo = demos.find((demo) => demo.key === activeKey)!.Component

  return (
    <>
      <nav className="tabs" role="tablist" aria-label="Hook 演示">
        {demos.map((demo) => (
          <button
            key={demo.key}
            role="tab"
            aria-selected={demo.key === activeKey}
            className={demo.key === activeKey ? 'tab active' : 'tab'}
            onClick={() => setActiveKey(demo.key)}
          >
            {demo.label}
          </button>
        ))}
      </nav>
      <div role="tabpanel">
        <ActiveDemo />
      </div>
    </>
  )
}

export default App
