export default function App() {
  return (
    <main className="min-h-screen bg-[#FAFDFF] text-[#0B1F3A] flex items-center justify-center p-6">
      <section className="w-full max-w-xl rounded-3xl bg-white border border-[#D6E6F7] shadow-sm p-8 space-y-6">
        <div className="flex items-center gap-4">
          <div className="h-14 w-14 rounded-full bg-gradient-to-br from-[#0A4DA2] to-[#38BDF8] flex items-center justify-center shrink-0">
            <svg width="32" height="32" viewBox="0 0 32 32" fill="none" aria-hidden="true">
              <path
                d="M5 13C8.5 9.5 12.5 9.5 16 13C19.5 16.5 23.5 16.5 27 13"
                stroke="white"
                strokeWidth="2.8"
                strokeLinecap="round"
              />
              <path
                d="M5 19.5C8.5 16 12.5 16 16 19.5C19.5 23 23.5 23 27 19.5"
                stroke="#E0F2FE"
                strokeWidth="2.4"
                strokeLinecap="round"
              />
            </svg>
          </div>
          <div>
            <h1 className="text-2xl font-semibold tracking-tight text-[#0A4DA2]">Волна</h1>
            <p className="text-sm text-[#5A7696]">
              Kotlin Multiplatform + Rust single-binary backend + VolnaDB (512 MB)
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-sm">
          <div className="rounded-2xl bg-[#F0F7FF] p-4">
            <div className="font-medium text-[#0A4DA2]">Клиент KMP</div>
            <p className="mt-1 text-xs text-[#5A7696]">
              shared / androidApp / desktopApp / iosApp
            </p>
          </div>
          <div className="rounded-2xl bg-[#F0F7FF] p-4">
            <div className="font-medium text-[#0A4DA2]">Сервер Rust</div>
            <p className="mt-1 text-xs text-[#5A7696]">
              1 бинарник, 1 порт (e1.aurorix.net:20833), VolnaDB 512 МБ в файл
            </p>
          </div>
          <div className="rounded-2xl bg-[#F0F7FF] p-4">
            <div className="font-medium text-[#0A4DA2]">GitHub Actions</div>
            <p className="mt-1 text-xs text-[#5A7696]">
              .github/workflows/volna-builder.yml
            </p>
          </div>
        </div>
      </section>
    </main>
  );
}
