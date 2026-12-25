import { Link, Outlet, ScrollRestoration } from 'react-router'
import { Footer } from './Footer'
import { ScrollToTopButton } from './ScrollToTopButton'

export function Layout() {
  return (
    <div className="flex min-h-svh flex-col bg-page">
      <header className="bg-header text-header-foreground">
        <div className="mx-auto flex h-14 max-w-6xl items-center px-4">
          <Link
            to="/"
            className="flex items-center gap-2 rounded-sm outline-none focus-visible:ring-2 focus-visible:ring-header-foreground focus-visible:ring-offset-4 focus-visible:ring-offset-header"
          >
            <span aria-hidden className="size-2 shrink-0 rounded-full bg-primary" />
            <span className="font-heading text-base font-semibold tracking-tight">Review Analyzer</span>
            <span className="hidden text-sm text-header-muted sm:inline">이 게임, 나한테 맞을까?</span>
          </Link>
        </div>
      </header>
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8">
        <Outlet />
      </main>
      <Footer />
      <ScrollToTopButton />
      <ScrollRestoration />
    </div>
  )
}
