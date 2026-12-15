
import type { ReactNode } from "react";
import useDataTable from "./useDataTable";
import  type {
  DataTableColumn,
  SortConfig,
} from "./useDataTable"

interface DataTableProps<T> {
  rows: T[];
  columns: DataTableColumn<T>[];
  onRowClick?: (row: T) => void;
  isSelectable?: boolean;
  selectedIds?: (string | number)[];
  onSelect?: (id: string | number, isSelected: boolean) => void;
  rowTemplate?: (row: T) => ReactNode;
  emptyTemplate?: ReactNode;
  cellTemplate?: (row: T, column: DataTableColumn<T>) => ReactNode;
  initialSort?: SortConfig<T>;
  gridColumns?: number;
}

function DataTable<T extends { id: string | number }>({
  rows,
  columns,
  onRowClick,
  isSelectable = false,
  selectedIds = [],
  onSelect,
  rowTemplate,
  emptyTemplate,
  cellTemplate,
  initialSort,
  gridColumns,
}: DataTableProps<T>) {
  const {
    sortedRows,
    sortConfig,
    handleSort,
    isSelected,
    handleSelect,
  } = useDataTable({
    rows,
    columns,
    selectedIds,
    onSelect,
    initialSort,
  });

  if (rows.length === 0) {
    return (
      <div className="p-6 text-center text-gray-500">
        {emptyTemplate || "No data available."}
      </div>
    );
  }

  // Card grid layout
  if (gridColumns && rowTemplate) {
    return (
      <div
        className="grid gap-4"
        style={{
          gridTemplateColumns: `repeat(${gridColumns}, minmax(0, 1fr))`,
        }}
      >
        {sortedRows.map((row) => (
          <div
            key={row.id}
            onClick={() => onRowClick?.(row)}
            className={onRowClick ? "cursor-pointer" : ""}
          >
            {isSelectable && (
              <input
                type="checkbox"
                checked={isSelected(row.id)}
                onClick={(event) => event.stopPropagation()}
                onChange={(event) =>
                  handleSelect(row.id, event.target.checked)
                }
              />
            )}

            {rowTemplate(row)}
          </div>
        ))}
      </div>
    );
  }

  // Normal table layout
  return (
    <div className="w-full overflow-x-auto">
      <table className="w-full border-collapse text-left">
        <thead>
          <tr className="border-b bg-gray-100">
            {isSelectable && <th className="p-3">Select</th>}

            {columns.map((column) => (
              <th key={String(column.key)} className="p-3">
                <button
                  type="button"
                  disabled={!column.sortable}
                  onClick={() => handleSort(column.key)}
                  className={
                    column.sortable
                      ? "font-semibold hover:text-blue-600"
                      : "font-semibold cursor-default"
                  }
                >
                  {column.header}

                  {sortConfig?.key === column.key &&
                    (sortConfig.direction === "asc" ? " ↑" : " ↓")}
                </button>
              </th>
            ))}
          </tr>
        </thead>

        <tbody>
          {sortedRows.map((row) => (
            <tr
              key={row.id}
              onClick={() => onRowClick?.(row)}
              className={`border-b ${
                onRowClick ? "cursor-pointer hover:bg-gray-50" : ""
              }`}
            >
              {isSelectable && (
                <td className="p-3">
                  <input
                    type="checkbox"
                    checked={isSelected(row.id)}
                    onClick={(event) => event.stopPropagation()}
                    onChange={(event) =>
                      handleSelect(row.id, event.target.checked)
                    }
                  />
                </td>
              )}

              {columns.map((column) => (
                <td key={String(column.key)} className="p-3">
                  {cellTemplate
                    ? cellTemplate(row, column)
                    : String(row[column.key] ?? "")}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default DataTable;
