import { ArrowRight } from 'lucide-react'
import { ThemeToggle } from './ThemeToggle'
import { Button } from './ui/button'

export function HomePage({ onProceed }: { onProceed: () => void }) {
  return (
    <div className="relative flex min-h-screen w-full items-center justify-center overflow-hidden bg-background p-4 antialiased font-sans">
      <div className="pointer-events-none absolute -top-40 -left-40 size-96 rounded-full bg-primary/10 blur-3xl" />
      <div className="pointer-events-none absolute -right-40 -bottom-40 size-96 rounded-full bg-purple-500/10 blur-3xl" />

      <div className="absolute top-4 right-4 z-10">
        <ThemeToggle />
      </div>

      <Button size="lg" onClick={onProceed} className="z-10 h-10 gap-2 px-6 text-sm shadow-sm">
        Proceed to Playground
        <ArrowRight className="size-4" />
      </Button>
    </div>
  )
}
