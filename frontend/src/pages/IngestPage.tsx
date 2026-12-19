import { Download, Upload } from 'lucide-react'
import { useMemo, useState, type ChangeEvent, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { ingestApi } from '@/api/endpoints'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { InfoTip } from '@/components/ui/info-tip'
import { Input, Textarea } from '@/components/ui/input'
import { Switch } from '@/components/ui/switch'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { parseLinkedInProfileUrl } from '@/lib/linkedin'
import { currentIstDateTimeInput, formatIst, istInputToUtcIso } from '@/lib/time'
import type { IngestResponse } from '@/types/api'

export function IngestPage() {
  const navigate = useNavigate()
  const [activeTab, setActiveTab] = useState('single')
  const [singleUrl, setSingleUrl] = useState('')
  const [singleNote, setSingleNote] = useState('')
  const [batchText, setBatchText] = useState('')
  const [csvFile, setCsvFile] = useState<File | null>(null)
  const [csvPreviewRows, setCsvPreviewRows] = useState<string[]>([])

  const [scheduleEnabled, setScheduleEnabled] = useState(false)
  const [scheduleIst, setScheduleIst] = useState(currentIstDateTimeInput)

  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<IngestResponse | null>(null)

  const batchValidation = useMemo(() => {
    const lines = batchText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean)
    const valid: string[] = []
    const invalidLines: number[] = []

    lines.forEach((line, idx) => {
      const parsed = parseLinkedInProfileUrl(line)
      if (parsed) {
        valid.push(parsed.canonicalUrl)
      } else {
        invalidLines.push(idx + 1)
      }
    })
    return { valid, invalidLines, total: lines.length }
  }, [batchText])

  const scheduledUtcIso = useMemo(
    () => (scheduleEnabled ? istInputToUtcIso(scheduleIst) : null),
    [scheduleEnabled, scheduleIst],
  )

  const handleCsvSelect = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] ?? null
    setCsvFile(file)
    setError(null)
    if (!file) {
      setCsvPreviewRows([])
      return
    }
    const text = await file.text()
    setCsvPreviewRows(
      text
        .split(/\r?\n/)
        .filter((l) => l.trim().length > 0)
        .slice(0, 5),
    )
  }

  const downloadSampleCsv = () => {
    const sample = 'url,notes\nhttps://www.linkedin.com/in/john-doe,"PSG CSE 2024"\nhttps://www.linkedin.com/in/jane-smith,"Alumni"\n'
    const blob = new Blob([sample], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'sample-ingest.csv'
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setResult(null)

    if (scheduleEnabled && !scheduledUtcIso) {
      setError('Enter a valid IST date and time.')
      return
    }

    setSubmitting(true)
    try {
      let res: IngestResponse
      if (activeTab === 'single') {
        const parsed = parseLinkedInProfileUrl(singleUrl)
        if (!parsed) {
          setError('Enter a valid https://www.linkedin.com/in/<username> URL.')
          setSubmitting(false)
          return
        }
        res = await ingestApi.single({
          url: parsed.canonicalUrl,
          scheduled: scheduledUtcIso,
          notes: singleNote.trim() ? [singleNote.trim()] : undefined,
        })
      } else if (activeTab === 'batch') {
        if (batchValidation.valid.length === 0) {
          setError('Enter at least one valid LinkedIn profile URL.')
          setSubmitting(false)
          return
        }
        if (batchValidation.invalidLines.length > 0) {
          setError(`Fix invalid URL(s) on line(s): ${batchValidation.invalidLines.join(', ')}.`)
          setSubmitting(false)
          return
        }
        res = await ingestApi.batch({
          profiles: batchValidation.valid.map((url) => ({
            url,
            scheduled: scheduledUtcIso,
          })),
        })
      } else {
        if (!csvFile) {
          setError('Select a CSV file to upload.')
          setSubmitting(false)
          return
        }
        res = await ingestApi.csv(csvFile)
      }
      setResult(res)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Ingestion failed.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="mx-auto max-w-2xl">
      <div className="mb-5">
        <div className="flex items-center gap-1.5">
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Add Profiles
          </h1>
          <InfoTip
            text="Paste LinkedIn profile links or upload a CSV to queue them for lookup. Duplicates are skipped automatically."
            label="About Add Profiles"
          />
        </div>
        <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          Queue alumni LinkedIn profiles one at a time, as a list, or from a CSV file.
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
        >
          {error}
        </div>
      )}

      <form
        onSubmit={handleSubmit}
        className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]"
      >
        <Tabs value={activeTab} onValueChange={setActiveTab}>
          <TabsList className="px-5">
            <TabsTrigger value="single">Single Link</TabsTrigger>
            <TabsTrigger value="batch">Paste List</TabsTrigger>
            <TabsTrigger value="csv">Upload CSV</TabsTrigger>
          </TabsList>

          <div className="p-5">
            <TabsContent value="single" className="space-y-4">
              <div>
                <label className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  LinkedIn Profile URL
                </label>
                <Input
                  value={singleUrl}
                  onChange={(e) => setSingleUrl(e.target.value)}
                  placeholder="https://www.linkedin.com/in/john-doe"
                  className="font-mono text-xs"
                  disabled={submitting}
                />
              </div>
              <div>
                <label className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Note <span className="text-zinc-400">(optional)</span>
                </label>
                <Input
                  value={singleNote}
                  onChange={(e) => setSingleNote(e.target.value)}
                  placeholder="e.g., PSG CSE 2024"
                  disabled={submitting}
                />
              </div>
            </TabsContent>

            <TabsContent value="batch" className="space-y-2.5">
              <label className="block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                Profile URLs (one per line, max 500)
              </label>
              <Textarea
                value={batchText}
                onChange={(e) => setBatchText(e.target.value)}
                placeholder={'https://www.linkedin.com/in/arjun-kumar\nhttps://www.linkedin.com/in/priya-nair'}
                className="min-h-[150px] font-mono text-xs"
                disabled={submitting}
              />
              <div className="flex items-center gap-4 text-[11px] tabular-nums">
                <span className="text-emerald-600 dark:text-emerald-400">
                  ● {batchValidation.valid.length} valid
                </span>
                {batchValidation.invalidLines.length > 0 && (
                  <span className="text-red-600 dark:text-red-400">
                    ● {batchValidation.invalidLines.length} invalid (line{' '}
                    {batchValidation.invalidLines.slice(0, 5).join(', ')})
                  </span>
                )}
              </div>
            </TabsContent>

            <TabsContent value="csv" className="space-y-3">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Upload CSV File
                </span>
                <Button type="button" variant="outline" size="sm" onClick={downloadSampleCsv}>
                  <Download className="h-3.5 w-3.5" />
                  Sample CSV
                </Button>
              </div>

              <label className="flex cursor-pointer flex-col items-center justify-center rounded-lg border border-dashed border-zinc-300 bg-zinc-50 px-4 py-7 text-center hover:border-lime-500 dark:border-[#3F3F46] dark:bg-[#18181B] dark:hover:border-lime-400">
                <Upload className="mb-2 h-5 w-5 text-zinc-400" />
                <span className="text-xs font-medium text-zinc-700 dark:text-zinc-200">
                  {csvFile ? csvFile.name : 'Choose a .csv file'}
                </span>
                <span className="mt-1 text-[11px] text-zinc-500 dark:text-[#71717A]">
                  UTF-8 CSV with LinkedIn profile URLs
                </span>
                <input
                  type="file"
                  accept=".csv,text/csv"
                  onChange={handleCsvSelect}
                  className="hidden"
                  disabled={submitting}
                />
              </label>

              {csvPreviewRows.length > 0 && (
                <div className="rounded-md border border-zinc-200 bg-zinc-50 p-3 dark:border-[#27272A] dark:bg-[#18181B]">
                  <div className="mb-1.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                    Preview (first {csvPreviewRows.length} lines)
                  </div>
                  <pre className="overflow-x-auto font-mono text-[11px] text-zinc-700 dark:text-zinc-300">
                    {csvPreviewRows.join('\n')}
                  </pre>
                </div>
              )}
            </TabsContent>

            {activeTab !== 'csv' && (
              <div className="mt-5 border-t border-zinc-200 pt-4 dark:border-[#27272A]">
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-2.5">
                    <Switch
                      checked={scheduleEnabled}
                      onCheckedChange={setScheduleEnabled}
                      aria-label="Schedule for later"
                    />
                    <span className="text-xs font-medium text-zinc-700 dark:text-zinc-300">
                      Schedule for later
                    </span>
                  </div>
                  <Pill className="tabular-nums">IST (UTC+05:30)</Pill>
                </div>

                {scheduleEnabled && (
                  <div className="mt-3 space-y-1.5">
                    <Input
                      type="datetime-local"
                      value={scheduleIst}
                      onChange={(e) => setScheduleIst(e.target.value)}
                      className="max-w-xs tabular-nums"
                      disabled={submitting}
                    />
                    {scheduledUtcIso && (
                      <p className="text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                        Runs at: {formatIst(scheduledUtcIso)} · {scheduledUtcIso}
                      </p>
                    )}
                  </div>
                )}
              </div>
            )}
          </div>
        </Tabs>

        <div className="flex items-center justify-between border-t border-zinc-200 px-5 py-3 dark:border-[#27272A]">
          <span className="text-[11px] text-zinc-500 dark:text-[#71717A]">
            Duplicates are skipped automatically
          </span>
          <Button type="submit" disabled={submitting}>
            {submitting ? 'Ingesting...' : 'Ingest Profiles'}
          </Button>
        </div>
      </form>

      {result && (
        <div className="mt-4 rounded-lg border border-zinc-200 bg-white p-4 dark:border-[#27272A] dark:bg-[#111113]">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="text-xs font-medium text-zinc-950 tabular-nums dark:text-[#FAFAFA]">
              Created: {result.createdCount} · Duplicates skipped: {result.duplicateCount}
            </div>
            <Button variant="outline" size="sm" onClick={() => navigate('/profiles')}>
              View in Profiles
            </Button>
          </div>
        </div>
      )}
    </div>
  )
}
