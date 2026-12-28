import { useState } from 'react'
import { HomePage } from './components/HomePage'
import { Playground } from './components/Playground'

export function App() {
  const [view, setView] = useState<'home' | 'playground'>('home')

  if (view === 'home') {
    return <HomePage onProceed={() => setView('playground')} />
  }

  return <Playground onBackHome={() => setView('home')} />
}

export default App
