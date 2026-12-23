import { useState, useRef } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowLeft, ArrowRight, Check, Pencil, LoaderCircle, Info } from 'lucide-react'
import { useForm, Controller } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useIsMutating, useQueryClient } from '@tanstack/react-query'
import { api, ApiError, browserMode } from '../api/client'
import { useCriteria, recordKey } from '../api/queries'
import { questionnaire, profile, type Criteria, type Submission } from '../api/contracts'
import { Failure, Loading, PageHeading, toResult } from '../components/Common'
import { Details, fields } from '../features/Profile'
import { guide } from '../features/factors'
import sample from '../api/mediqueue.json'

export default function Wizard() {
  const criteria = useCriteria()
  if (criteria.isError) return <Failure error={criteria.error} retry={criteria.refetch} />
  if (!criteria.data) return <Loading>Loading the questionnaire…</Loading>
  return <Questionnaire rules={criteria.data} />
}
const steps = ['Startup information', 'Founder ratings', 'Review']
const mutationKey = ['evaluate']
function Questionnaire({ rules }: { rules: Criteria }) {
  const [step, setStep] = useState(0)
  const nav = useNavigate()
  const qc = useQueryClient()
  const {
    register,
    reset,
    control,
    watch,
    getValues,
    trigger,
    handleSubmit,
    formState: { errors, isSubmitting, isDirty },
  } = useForm<Submission>({
    defaultValues: { ratings: {} },
    resolver: zodResolver(questionnaire(rules)),
    shouldUnregister: false,
    mode: 'onSubmit',
  })
  const count = Object.values(watch('ratings') ?? {}).filter((v) => typeof v === 'number').length
  const busy = useIsMutating({ mutationKey }) > 0
  const locked = useRef(false)
  const save = useMutation({
    mutationKey,
    mutationFn: api.evaluate,
    retry: false,
    onSuccess: (result) => {
      qc.setQueryData(recordKey(result.id), result)
      void qc.invalidateQueries({ queryKey: ['history'] })
      void nav(toResult(result.id), { replace: true })
    },
  })
  function go(next: number) {
    setStep(next)
    requestAnimationFrame(() => {
      window.scrollTo({ top: 0, behavior: 'instant' })
      document.getElementById('wizard-step')?.focus({ preventScroll: true })
    })
  }
  async function next() {
    if (step === 0) {
      if (
        await trigger(
          fields.map(([key]) => key),
          { shouldFocus: true },
        )
      )
        go(1)
    } else if (step === 1) {
      const valid = await trigger('ratings')
      if (valid) go(2)
      else {
        const missing = rules.factors.find((f) => getValues('ratings')[f.key] === undefined)
        if (missing) document.getElementById('rating-' + missing.key)?.focus()
      }
    }
  }
  function submit(data: Submission) {
    if (locked.current || qc.isMutating({ mutationKey })) return
    locked.current = true
    save.mutate(data, {
      onError: () => {
        locked.current = false
      },
    })
  }
  const values = getValues()
  const inputProps = {
    onChange: () => {
      if (save.isError) save.reset()
    },
  }
  const ratings = Array.from(
    { length: rules.maxRating - rules.minRating + 1 },
    (_, i) => rules.minRating + i,
  )
  return (
    <div className="wizard">
      <PageHeading
        title="New validation"
        action={browserMode && step === 0 && !isDirty && (
          <button className="btn secondary" onClick={() => reset(sample, { keepDefaultValues: true })}>
            Try MediQueue
          </button>
        )}
        description={browserMode ? "Your evaluation is saved in this browser. Use non-sensitive examples." : "Use non-sensitive information. Everyone in this workspace can view saved reports."}
      />
      <ol className="progress">
        {steps.map((s, i) => (
          <li
            key={s}
            aria-current={step === i ? 'step' : undefined}
            className={step >= i ? 'current' : ''}
          >
            <span>{i < step ? <Check /> : i + 1}</span>
            {s}
          </li>
        ))}
      </ol>
      <form
        noValidate
        autoComplete="off"
        onSubmit={(e) => {
          e.preventDefault()
          if (step < 2) {
            void next()
            return
          }
          void handleSubmit(submit, (errs) =>
            go(Object.keys(errs).some((key) => key !== 'ratings') ? 0 : 1),
          )(e)
        }}
      >
        <div className="wizard-title" id="wizard-step" tabIndex={-1}>
          <h2>{['Describe your startup', 'Rate your assumptions', 'Review your evaluation'][step]}</h2>
          <p>
            {step === 0
              ? 'All seven fields are required. You can edit them before submitting.'
              : step === 1
                ? 'Choose each rating yourself. These estimates reflect your current knowledge.'
                : browserMode ? 'Check the inputs below. Submitting will save the evaluation in this browser.' : 'Check the inputs below. Submitting will save a new evaluation in the shared history.'}
          </p>
          {step === 1 && (
            <span className="pill" role="status">
              {count} of {rules.factors.length} rated
            </span>
          )}
        </div>
        {step === 0 && (
          <div className="panel pad field-grid">
            {fields.map(([key, label, placeholder]) => {
              const multiline = key === 'problem' || key === 'solution'
              const props = {
                id: key,
                ...register(key, inputProps),
                placeholder,
                required: true,
                maxLength: profile.shape[key].maxLength ?? undefined,
                'aria-invalid': !!errors[key],
                'aria-describedby': errors[key] ? key + '-error' : undefined,
              }
              return (
                <div key={key} className={multiline || key === 'revenueModel' ? 'wide' : ''}>
                  <label htmlFor={key}>{label}</label>
                  {multiline ? (
                    <textarea {...props} rows={key === 'problem' ? 5 : 4} />
                  ) : (
                    <input type="text" {...props} />
                  )}
                  {errors[key] && (
                    <p className="invalid" id={key + '-error'} role="alert">
                      {errors[key].message}
                    </p>
                  )}
                </div>
              )
            })}
          </div>
        )}
        {step === 1 &&
          rules.factors.map((factor, i) => {
            const hint = guide[factor.key]
            return (
              <Controller
                key={factor.key}
                control={control}
                name={`ratings.${factor.key}`}
                render={({ field, fieldState }) => (
                  <fieldset className="panel question" aria-describedby={'hint-' + i}>
                    <legend className="sr-only">{factor.label}</legend>
                    <div className="panel-top">
                      <h3>
                        <small>{String(i + 1).padStart(2, '0')}</small>
                        {factor.label}
                      </h3>
                      <span className="pill">{factor.weight}% weight</span>
                    </div>
                    <p id={'hint-' + i}>
                      {hint?.question} Choose from {rules.minRating} to {rules.maxRating}.
                    </p>
                    <div className="scale">
                      {ratings.map((n, index) => (
                        <label key={n}>
                          <input
                            type="radio"
                            className="sr-only"
                            id={index === 0 ? 'rating-' + factor.key : undefined}
                            ref={index === 0 ? field.ref : undefined}
                            value={n}
                            name={field.name}
                            checked={field.value === n}
                            onChange={() => {
                              if (save.isError) save.reset()
                              field.onChange(n)
                            }}
                          />
                          <span>{n}</span>
                        </label>
                      ))}
                    </div>
                    {fieldState.error && (
                      <p className="invalid" role="alert">
                        Select a rating for {factor.label.toLowerCase()}.
                      </p>
                    )}
                    {hint && (
                      <div className="guide">
                        {(['low', 'mid', 'high'] as const).map((k, j) => (
                          <p key={k}>
                            <b>{['Low', 'Medium', 'High'][j]}</b>
                            {hint[k]}
                          </p>
                        ))}
                      </div>
                    )}
                  </fieldset>
                )}
              />
            )
          })}
        {step === 2 && (
          <>
            <section className="panel pad">
              <div className="panel-top">
                <h2>Startup information</h2>
                <button className="link" type="button" disabled={busy} onClick={() => go(0)}>
                  <Pencil />
                  Edit information
                </button>
              </div>
              <Details data={values} />
            </section>
            <section className="panel pad">
              <div className="panel-top">
                <h2>Founder ratings</h2>
                <button className="link" type="button" disabled={busy} onClick={() => go(1)}>
                  <Pencil />
                  Edit ratings
                </button>
              </div>
              <dl className="review">
                {rules.factors.map((f) => (
                  <div key={f.key}>
                    <dt>{f.label}</dt>
                    <dd>
                      {values.ratings[f.key]}/{rules.maxRating}
                    </dd>
                  </div>
                ))}
              </dl>
            </section>
            <div className="notice">
              <Info />
              <p>{rules.limitations} AI analysis is optional and requires separate confirmation.</p>
            </div>
            {save.isError && (
              <>
                <Failure error={save.error} />
                {(!(save.error instanceof ApiError) || save.error.status !== 400) && (
                  <p>
                    Before trying again,{' '}
                    <Link className="link" to="/history">
                      check history
                    </Link>{' '}
                    for a saved evaluation.
                  </p>
                )}
              </>
            )}
          </>
        )}
        <div className="wizard-foot">
          {step > 0 ? (
            <button className="btn secondary" type="button" disabled={busy} onClick={() => go(step - 1)}>
              <ArrowLeft />
              Back
            </button>
          ) : (
            <Link to="/dashboard" className="link">
              Cancel
            </Link>
          )}
          <button className="btn primary" type="submit" disabled={busy || isSubmitting}>
            {busy ? (
              <>
                <LoaderCircle className="spin" />
                Saving…
              </>
            ) : step === 2 ? (
              'Submit validation'
            ) : step === 0 ? (
              'Continue to ratings'
            ) : (
              'Review validation'
            )}
            {!busy && <ArrowRight />}
          </button>
        </div>
      </form>
    </div>
  )
}
