import './App.css'
import { useState } from 'react';

function App() {

  const [items, setItems] = useState(['A', 'B', 'C']);

  return (
    <>
      <button onClick={() => setItems(items.slice(1))}>删除第一项</button>
      <ul>
        {items.map((item, index) => (
          <li key={index}>
            {item} <input placeholder="备注" />
          </li>
        ))}
      </ul>
    </>
  );
}

export default App
