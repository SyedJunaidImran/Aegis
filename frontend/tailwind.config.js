/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        aegis: {
          plum: '#160D1B',         // Deep Plum primary background
          surface: '#25182B',      // Dark Surface for cards and panels
          'surface-light': '#32203A', // Lighter surface for hover/elevated cards
          'surface-dark': '#1C1123',  // Darker container surface
          magenta: '#D51BDD',      // Neon Magenta primary CTA & active states
          'magenta-hover': '#BF15C7',
          lavender: '#A76CE8',     // Lavender secondary accents
          'lavender-dark': '#5E3D85',
          orange: '#D9823B',       // Warm Orange for gradients & alerts
          offwhite: '#F4EDF7',     // Off-white for headings & high-contrast text
          muted: '#9E8CAA',        // Muted lavender-gray for secondary text
          border: '#3B2844',       // Subtle dark borders
          'border-light': '#523A5F',
          success: '#39D6A0',      // Verified / active / success green
          error: '#FF557A',        // Error / rejected / expired pink-red
        }
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
      },
      boxShadow: {
        'magenta': '0 0 25px -5px rgba(213, 27, 221, 0.35)',
        'magenta-sm': '0 0 15px -3px rgba(213, 27, 221, 0.25)',
        'card': '0 10px 30px -10px rgba(10, 5, 14, 0.7)',
      }
    },
  },
  plugins: [],
}
