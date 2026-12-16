// FILE: frontend/src/components/ProgressStepper.jsx
import React from 'react';
import { useNavigate } from 'react-router-dom';
import { Check, Shirt, Camera, Cpu, Sparkles } from 'lucide-react';

export default function ProgressStepper({ activeStep }) {
  const navigate = useNavigate();
  const steps = [
    { id: 1, label: 'Select Outfit', icon: Shirt, path: '/' },
    { id: 2, label: 'Photo Capture', icon: Camera, path: '/capture' },
    { id: 3, label: 'AI Fitting', icon: Cpu, path: '/fitting' },
    { id: 4, label: 'Fit Analysis', icon: Sparkles, path: '/result' }
  ];
  const progress = ((activeStep - 1) / (steps.length - 1)) * 100;

  return (
    <nav aria-label="Try-on progress" className="w-full max-w-4xl mx-auto mb-10 px-1 sm:px-4">
      <ol className="relative flex items-center justify-between list-none p-0 m-0">
        <li aria-hidden="true" className="absolute top-6 left-[12.5%] right-[12.5%] h-0.5 -translate-y-1/2 bg-[#E8E2D5]">
          <span
            className="block h-full bg-[#8C6D3F] transition-[width] duration-500 ease-out motion-reduce:transition-none"
            style={{ width: `${progress}%` }}
          />
        </li>

        {steps.map((step) => {
          const Icon = step.icon;
          const isCompleted = step.id < activeStep;
          const isCurrent = step.id === activeStep;
          const IconContent = isCompleted
            ? <Check className="w-4 h-4 text-[#C59B27]" aria-hidden="true" />
            : <Icon className="w-4 h-4" aria-hidden="true" />;

          return (
            <li
              key={step.id}
              aria-current={isCurrent ? 'step' : undefined}
              className="relative z-10 flex flex-1 flex-col items-center"
            >
              {isCompleted ? (
                <button
                  type="button"
                  aria-label={`Go to ${step.label}`}
                  onClick={() => navigate(step.path)}
                  className="flex flex-col items-center rounded-xl focus-visible:outline-offset-4"
                >
                  <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[#1A1817] text-white shadow-md ring-2 ring-[#8C6D3F]/20 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg">
                    {IconContent}
                  </span>
                  <span className="mt-2.5 max-w-[72px] text-center text-[9px] font-semibold leading-tight tracking-tight text-[#57524A] transition-colors sm:max-w-none sm:text-[11px]">
                    {step.label}
                  </span>
                </button>
              ) : (
                <>
                  <span
                    className={`flex h-12 w-12 items-center justify-center rounded-full transition-all duration-300 ${
                      isCurrent
                        ? 'bg-[#1A1817] text-white shadow-md ring-4 ring-[#8C6D3F]/20'
                        : 'border border-[#E8E2D5] bg-white text-[#6E675F] shadow-sm'
                    }`}
                  >
                    {IconContent}
                  </span>
                  <span
                    className={`mt-2.5 max-w-[72px] text-center text-[9px] font-semibold leading-tight tracking-tight sm:max-w-none sm:text-[11px] ${
                      isCurrent ? 'font-bold text-[#1A1817]' : 'text-[#6E675F]'
                    }`}
                  >
                    {step.label}
                    {isCurrent && <span className="sr-only"> (current step)</span>}
                  </span>
                </>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
