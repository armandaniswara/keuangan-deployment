/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,js,ts,jsx,tsx}'],
  darkMode: 'class',
  theme: {
    extend: {
      colors: {
        primary: {
          50: '#F3F5F9', 100: '#E5EAF3', 200: '#CCD5E5', 300: '#B3BCCD',
          400: '#9FABC0', 500: '#60779C', 600: '#405881', 700: '#33496F',
          800: '#2A3C5B', 900: '#20304B',
        },
        gray: {
          50: '#F8F9FA', 100: '#F1F3F6', 200: '#EBEDF1', 300: '#D6DBE4',
          400: '#9FABC0', 500: '#68758B', 600: '#516079', 700: '#35445D',
          800: '#202D44', 900: '#141F32', 950: '#101827',
        },
      },
      boxShadow: {
        panel: '0 3px 12px rgb(32 48 75 / 0.035)',
      },
    },
  },
}
