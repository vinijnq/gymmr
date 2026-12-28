import { Still, registerRoot } from 'remotion'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { Mascot, Bro, Logo } from './Art'
import { red, ink, milk, star, gold, pen } from './desenho'

function Capa() {
  return (
    <svg viewBox="0 0 540 960" width="1080" height="1920" style={{ fontFamily: 'Lilita One' }}>
      <rect width="540" height="960" fill={red} />
      <g fill="none" stroke={milk} strokeWidth="2">
        {[0, 1, 2, 3, 4, 5].map((i) => (
          <path key={i} d="M-60 10Q169 4 261 215T600 473" transform={`translate(0 ${i * 30})`} />
        ))}
      </g>
      <circle cx="270" cy="541" r="263" fill={milk} {...pen} />
      <g transform="translate(364 484) scale(.96)">
        <ellipse cy="259" rx="166" ry="21" fill="#f8c07c" />
        <Bro t={2.91} />
      </g>
      <g transform="translate(144 592) scale(1.17)">
        <ellipse cy="153" rx="112" ry="16" fill="#f8c07c" />
        <Mascot t={3.52} age={1} fear={1} />
      </g>
      <g transform="translate(119 402) rotate(-11)" {...pen}>
        <path
          fill={gold}
          d="M-92 -43L-67 -41L-61 -72L-36 -55L-12 -88L6 -54L39 -71L45 -44L79 -52L67 -23L97 -9L69 10L88 31L46 33L48 55L7 40L-27 62L-38 36L-84 45L-69 10L-101 -2L-73 -17Z"
        />
        <text x="0" y="21" fontSize="90" textAnchor="middle" stroke="none" fill={ink}>
          ?!
        </text>
      </g>
      <g
        transform="translate(268 194) rotate(-4)"
        textAnchor="middle"
        strokeLinejoin="round"
        stroke={ink}
        strokeWidth="15"
        paintOrder="stroke"
      >
        <text fontSize="83" fill={milk} y="0">
          O DONO
        </text>
        <text fontSize="82" fill={gold} y="76">
          DO SUPINO
        </text>
      </g>
      <g transform="translate(270 794)">
        <rect x="-136" y="-38" width="272" height="80" rx="40" fill={milk} {...pen} />
        <g transform="translate(-90 5) scale(.91)">
          <Logo />
        </g>
      </g>
      <path d={star} transform="translate(47 124)" fill={milk} />
      <path d={star} transform="translate(460 99)" fill={milk} />
      <path d={star} transform="translate(77 840)" fill={milk} />
      <path d={star} transform="translate(437 827)" fill={milk} />
    </svg>
  )
}
const Root = () => <Still id="Capa" width={1080} height={1920} component={Capa} />
registerRoot(Root)
