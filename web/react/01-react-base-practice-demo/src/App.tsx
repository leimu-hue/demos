import './App.css'

// import {lowerComponent} from './errorComponents/01-lowerComponent'
import {NoValidValue} from './errorComponents/02-no_valid_value'

function App() {
  // error: 小写会被识别为 HTML 标签，而不是 React 组件
  // return <lowerComponent />
  return <NoValidValue />
}

export default App
