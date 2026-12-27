import { useEffect, useRef, useState } from "react";
import { ArrowLeft, ArrowRight, ArrowUpRight, Check, ImagePlus, X } from "lucide-react";
import { Phone } from "./Phone";

const colors = [
  ["Laranja", "#ff995b"],
  ["Verde", "#96df99"],
  ["Azul", "#84c8ff"],
  ["Lilás", "#c2abff"],
  ["Rosa", "#ff99b9"],
] as const;
const screens = [
  [
    "today",
    "Treino do dia",
    "O plano considera o tempo disponível e os aparelhos da academia. Antes de começar, o aluno já sabe quais exercícios fazer e que carga usar.",
    "Abra o app e veja os exercícios, as séries e a sugestão de carga para hoje. Tudo de acordo com o seu tempo e os aparelhos disponíveis.",
  ],
  [
    "session-coach",
    "Coach entre as séries",
    "Pesou demais? O aluno fala com o coach por voz ou texto. A IA sugere ajustes de carga e descanso durante o treino.",
    "Diga ao coach se a série pesou ou ficou fácil. Ele ajusta a carga e o descanso para você continuar no seu ritmo.",
  ],
  [
    "food",
    "Diário alimentar",
    "A experiência continua fora da academia. Com uma foto da refeição, o aluno registra o prato e acompanha a estimativa de calorias e nutrientes.",
    "Tire uma foto do prato ou conte o que comeu. Veja a estimativa de calorias, proteínas, carboidratos e gorduras ao longo do dia.",
  ],
  [
    "training-review",
    "Evolução por músculo",
    "O resumo mensal mostra onde o aluno ganhou força e quais grupos musculares precisam de mais atenção no próximo plano.",
    "Compare a evolução da sua força por grupo muscular e veja onde focar no próximo mês.",
  ],
] as const;

export function Demo({ student }: { student: boolean }) {
  const [index, setIndex] = useState(0);
  const [name, setName] = useState("");
  const [color, setColor] = useState<string>(colors[0][1]);
  const [logo, setLogo] = useState("");
  const [error, setError] = useState("");
  const fileInput = useRef<HTMLInputElement>(null);
  useEffect(
    () => () => {
      if (logo) URL.revokeObjectURL(logo);
    },
    [logo],
  );

  async function selectLogo(file: File) {
    setError("");
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type) || file.size > 5 * 1024 * 1024) {
      setError("Use uma imagem PNG, JPG ou WebP de até 5 MB.");
      return;
    }
    const image = new Image();
    image.src = URL.createObjectURL(file);
    try {
      await image.decode();
      setLogo(image.src);
    } catch {
      URL.revokeObjectURL(image.src);
      setError("Não foi possível abrir essa imagem.");
    }
  }

  const slides = student ? screens : [["brand", "Teste sua marca", "", ""] as const, ...screens];
  const [file, title] = slides[index]!;
  const step = (delta: number) => setIndex((index + delta + slides.length) % slides.length);
  return (
    <section id="demo" className="wrap split">
      <div className="preview">
        {file === "brand" ? (
          <Phone student={false} identity={{ name, logo, color }} demo={() => step(1)} />
        ) : (
          <img
            key={file}
            loading="lazy"
            src={"/assets/" + file + ".png"}
            width="1078"
            height="2338"
            alt={"Tela do gymmr — " + title}
          />
        )}
      </div>
      <div className="tour">
        <span className="kicker">Por dentro do gymmr</span>
        <h2>
          {student ? (
            <>
              Do primeiro treino
              <br /> <em>ao próximo recorde.</em>
            </>
          ) : (
            <>
              Sua marca presente <em>em cada série.</em>
            </>
          )}
        </h2>
        <div className="pager">
          <button aria-label="Tela anterior" onClick={() => step(-1)}>
            <ArrowLeft />
          </button>
          <b aria-live="polite">{title}</b>
          <button aria-label="Próxima tela" onClick={() => step(1)}>
            <ArrowRight />
          </button>
        </div>
        <div className="choices">
          {slides.map(([id, label, gym, individual], position) => (
            <div key={id}>
              <button className="tab" onClick={() => setIndex(position)} aria-pressed={index === position}>
                <span>0{position + 1}</span> {label} <ArrowUpRight />
              </button>
              {position === index &&
                (id === "brand" ? (
                  <div className="customize">
                    <input
                      type="text"
                      value={name}
                      maxLength={22}
                      placeholder="Nome da sua academia"
                      aria-label="Nome da sua academia"
                      onChange={(e) => setName(e.target.value)}
                    />
                    <div className="tools">
                      <input
                        hidden
                        ref={fileInput}
                        type="file"
                        accept="image/png,image/jpeg,image/webp"
                        onChange={(event) => {
                          const file = event.target.files?.[0];
                          if (file) void selectLogo(file);
                          event.target.value = "";
                        }}
                      />
                      <button
                        className="upload"
                        onClick={() => {
                          if (logo) setLogo("");
                          else fileInput.current?.click();
                        }}
                      >
                        {logo ? (
                          <>
                            <X />
                            Remover
                          </>
                        ) : (
                          <>
                            <ImagePlus />
                            Seu logo
                          </>
                        )}
                      </button>
                      {colors.map(([label, hex]) => (
                        <button
                          key={hex}
                          className="color"
                          aria-label={label}
                          aria-pressed={hex === color}
                          style={{ backgroundColor: hex }}
                          onClick={() => setColor(hex)}
                        >
                          {hex === color && <Check />}
                        </button>
                      ))}
                    </div>
                    <small>Prévia local. Sua imagem fica só no navegador.</small>
                    {error && <small role="alert">{error}</small>}
                  </div>
                ) : (
                  <p>{student ? individual : gym}</p>
                ))}
            </div>
          ))}
        </div>
        <a className="textLink" href="#planos">
          {student ? "Conhecer o plano" : "Simular mensalidade"} <ArrowRight />
        </a>
      </div>
    </section>
  );
}
