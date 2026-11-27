/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        paper: '#F7F8FB',
        ink: { DEFAULT: '#161A33', soft: '#4A5070', faint: '#8A90AB' },
        line: '#E3E6F0',
        indigo: { 50: '#EEEFFC', 100: '#DCDEFA', 200: '#B9BCF4', 500: '#4A4FE0', 600: '#3A3FD1', 700: '#2E32A8', 900: '#1C1F66' },
        open: { DEFAULT: '#127A57', bg: '#E5F4EE' },
        soon: { DEFAULT: '#A8650B', bg: '#FCF1DE' },
        due: { DEFAULT: '#C8312F', bg: '#FCE8E7' },
      },
      fontFamily: {
        // Noto Sans Devanagari draws Marathi and Hindi (the Latin fonts have no Devanagari letters).
        display: ['"Bricolage Grotesque"', '"Noto Sans Devanagari"', 'system-ui', 'sans-serif'],
        sans: ['"Instrument Sans"', '"Noto Sans Devanagari"', 'system-ui', 'sans-serif'],
      },
      borderRadius: { xl2: '18px' },
      boxShadow: { card: '0 1px 2px rgba(22,26,51,.04), 0 4px 14px -6px rgba(22,26,51,.08)' },
    },
  },
  plugins: [],
}
